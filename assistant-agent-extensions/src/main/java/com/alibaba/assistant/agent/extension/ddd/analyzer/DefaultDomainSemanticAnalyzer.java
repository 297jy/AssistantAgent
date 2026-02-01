/*
 * Copyright 2024-2025 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.alibaba.assistant.agent.extension.ddd.analyzer;

import com.alibaba.assistant.agent.extension.ddd.analyzer.model.DomainComponentSemantics;
import com.alibaba.assistant.agent.extension.ddd.analyzer.model.DomainComponentSemantics.BusinessMethod;
import com.alibaba.assistant.agent.extension.ddd.analyzer.model.DomainComponentSemantics.RelatedConcept;
import com.alibaba.assistant.agent.extension.ddd.analyzer.model.DomainModelSemantics;
import com.alibaba.assistant.agent.extension.ddd.analyzer.model.DomainModelSemantics.BoundedContextSemantics;
import com.alibaba.assistant.agent.extension.ddd.analyzer.model.DomainModelSemantics.ComponentRelationship;
import com.alibaba.assistant.agent.extension.ddd.scanner.model.DomainComponentType;
import com.alibaba.assistant.agent.extension.ddd.scanner.model.DomainScanResult;
import com.alibaba.assistant.agent.extension.ddd.scanner.model.ScannedDomainComponent;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.messages.SystemMessage;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

/**
 * 默认领域语义分析器实现。
 *
 * <p>使用LLM对代码进行语义分析，提取业务含义。
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
public class DefaultDomainSemanticAnalyzer implements DomainSemanticAnalyzer {

    private static final Logger logger = LoggerFactory.getLogger(DefaultDomainSemanticAnalyzer.class);

    private final ChatModel chatModel;
    private final ObjectMapper objectMapper;
    private final AnalyzerConfig config;
    private final ExecutorService executorService;
    
    // 分析结果缓存 (sourceCodeHash -> DomainComponentSemantics)
    private final Map<String, DomainComponentSemantics> cache = new ConcurrentHashMap<>();

    private static final String SYSTEM_PROMPT = """
            你是一位DDD（领域驱动设计）专家，擅长分析Java代码并提取其领域语义。
            请分析提供的Java代码，提取以下信息：
            
            1. 业务含义：用一段话描述该类在业务中代表什么概念
            2. 限界上下文：根据包结构和业务含义推断它属于哪个业务领域
            3. 核心职责：列出该类的主要职责（不超过5条）
            4. 业务规则：识别代码中体现的业务规则和约束
            5. 不变量：识别必须始终保持为真的条件
            6. 相关概念：识别与该类相关的其他领域概念及其关系
            7. 关键方法：识别体现核心业务行为的方法
            
            请以JSON格式输出结果。
            """;

    private static final String ANALYSIS_PROMPT_TEMPLATE = """
            请分析以下Java代码的领域语义：
            
            ## 类信息
            - 类型: %s
            - 类名: %s
            - 包名: %s
            - 注解: %s
            
            ## 源代码
            ```java
            %s
            ```
            
            ## 输出格式（JSON）
            ```json
            {
              "businessDescription": "业务含义描述",
              "domainContext": "限界上下文名称",
              "responsibilities": ["职责1", "职责2"],
              "businessRules": ["规则1", "规则2"],
              "invariants": ["不变量1"],
              "relatedConcepts": [
                {"name": "概念名", "relationship": "关系类型"}
              ],
              "keyMethods": [
                {"name": "方法名", "description": "方法描述", "businessBehavior": "业务行为"}
              ]
            }
            ```
            
            请直接输出JSON，不要包含其他内容。
            """;

    public DefaultDomainSemanticAnalyzer(ChatModel chatModel) {
        this(chatModel, new DefaultAnalyzerConfig());
    }

    public DefaultDomainSemanticAnalyzer(ChatModel chatModel, AnalyzerConfig config) {
        this.chatModel = chatModel;
        this.config = config;
        this.objectMapper = new ObjectMapper();
        this.executorService = Executors.newFixedThreadPool(config.getConcurrentRequests());
    }

    @Override
    public DomainComponentSemantics analyze(ScannedDomainComponent component, String projectId) {
        // 检查缓存
        if (config.isCacheEnabled() && component.getSourceCodeHash() != null) {
            DomainComponentSemantics cached = cache.get(component.getSourceCodeHash());
            if (cached != null) {
                logger.debug("使用缓存的分析结果: {}", component.getClassName());
                return cached;
            }
        }

        logger.info("开始分析组件语义: {}", component.getClassName());

        try {
            // 构建分析prompt
            String prompt = buildAnalysisPrompt(component);
            
            // 调用LLM
            ChatResponse response = chatModel.call(new Prompt(List.of(
                    new SystemMessage(SYSTEM_PROMPT),
                    new UserMessage(prompt)
            )));

            String responseContent = response.getResult().getOutput().getText();
            
            // 解析LLM响应
            DomainComponentSemantics semantics = parseAnalysisResponse(responseContent, component, projectId);
            
            // 生成embedding文本
            semantics.generateEmbeddingText();
            
            // 缓存结果
            if (config.isCacheEnabled() && component.getSourceCodeHash() != null) {
                cache.put(component.getSourceCodeHash(), semantics);
            }

            logger.info("组件语义分析完成: {}", component.getClassName());
            return semantics;

        } catch (Exception e) {
            logger.error("分析组件语义失败: {}", component.getClassName(), e);
            // 返回基本信息
            return buildBasicSemantics(component, projectId);
        }
    }

    @Override
    public List<DomainComponentSemantics> analyzeBatch(List<ScannedDomainComponent> components, String projectId) {
        logger.info("开始批量分析 {} 个组件", components.size());
        
        List<DomainComponentSemantics> results = new ArrayList<>();
        List<List<ScannedDomainComponent>> batches = partition(components, config.getBatchSize());
        
        for (List<ScannedDomainComponent> batch : batches) {
            List<Future<DomainComponentSemantics>> futures = new ArrayList<>();
            
            for (ScannedDomainComponent component : batch) {
                futures.add(executorService.submit(() -> analyze(component, projectId)));
            }
            
            for (Future<DomainComponentSemantics> future : futures) {
                try {
                    DomainComponentSemantics semantics = future.get(60, TimeUnit.SECONDS);
                    results.add(semantics);
                } catch (Exception e) {
                    logger.error("批量分析中某个组件失败", e);
                }
            }
        }
        
        logger.info("批量分析完成，成功 {} 个", results.size());
        return results;
    }

    @Override
    public DomainModelSemantics analyzeAll(DomainScanResult scanResult) {
        logger.info("开始分析整个领域模型");
        
        DomainModelSemantics modelSemantics = new DomainModelSemantics();
        modelSemantics.setProjectId(scanResult.getProjectId());
        modelSemantics.setAnalyzedAt(LocalDateTime.now());
        
        // 分析所有组件
        List<ScannedDomainComponent> allComponents = scanResult.getAllComponents();
        List<DomainComponentSemantics> componentSemantics = analyzeBatch(allComponents, scanResult.getProjectId());
        modelSemantics.setComponents(componentSemantics);
        
        // 识别限界上下文
        List<BoundedContextSemantics> contexts = inferBoundedContexts(componentSemantics);
        modelSemantics.setBoundedContexts(contexts);
        
        // 推断组件关系
        List<ComponentRelationship> relationships = inferRelationships(componentSemantics, scanResult);
        modelSemantics.setRelationships(relationships);
        
        // 推断聚合成员关系
        Map<String, List<String>> aggregateMembership = inferAggregateMembership(componentSemantics, scanResult);
        modelSemantics.setAggregateMembership(aggregateMembership);
        
        logger.info("领域模型分析完成: {} 个组件, {} 个限界上下文, {} 个关系",
                componentSemantics.size(), contexts.size(), relationships.size());
        
        return modelSemantics;
    }

    private String buildAnalysisPrompt(ScannedDomainComponent component) {
        String sourceCode = component.getSourceCode();
        if (sourceCode == null || sourceCode.length() > 8000) {
            // 如果源码太长，只取关键部分
            sourceCode = truncateSourceCode(sourceCode, 8000);
        }
        
        return String.format(ANALYSIS_PROMPT_TEMPLATE,
                component.getType().getChineseName(),
                component.getClassName(),
                component.getPackageName(),
                String.join(", ", component.getAnnotations()),
                sourceCode);
    }

    private String truncateSourceCode(String sourceCode, int maxLength) {
        if (sourceCode == null) return "";
        if (sourceCode.length() <= maxLength) return sourceCode;
        
        // 尝试保留类声明和方法签名
        StringBuilder sb = new StringBuilder();
        String[] lines = sourceCode.split("\n");
        
        for (String line : lines) {
            if (sb.length() + line.length() > maxLength) break;
            
            // 保留重要的行
            String trimmed = line.trim();
            if (trimmed.startsWith("package ") ||
                trimmed.startsWith("import ") ||
                trimmed.startsWith("@") ||
                trimmed.startsWith("public ") ||
                trimmed.startsWith("private ") ||
                trimmed.startsWith("protected ") ||
                trimmed.contains("class ") ||
                trimmed.contains("interface ") ||
                trimmed.contains("enum ")) {
                sb.append(line).append("\n");
            }
        }
        
        return sb.toString();
    }

    private DomainComponentSemantics parseAnalysisResponse(String response, ScannedDomainComponent component, String projectId) {
        DomainComponentSemantics.Builder builder = DomainComponentSemantics.builder()
                .componentId(UUID.randomUUID().toString())
                .className(component.getClassName())
                .fullyQualifiedName(component.getFullyQualifiedName())
                .packageName(component.getPackageName())
                .type(component.getType())
                .projectId(projectId)
                .filePath(component.getFilePath() != null ? component.getFilePath().toString() : null)
                .annotations(component.getAnnotations())
                .sourceCodeHash(component.getSourceCodeHash())
                .analyzedBy(config.getModelName());

        try {
            // 提取JSON部分
            String jsonContent = extractJson(response);
            JsonNode root = objectMapper.readTree(jsonContent);
            
            if (root.has("businessDescription")) {
                builder.businessDescription(root.get("businessDescription").asText());
            }
            if (root.has("domainContext")) {
                builder.domainContext(root.get("domainContext").asText());
            }
            if (root.has("responsibilities")) {
                List<String> responsibilities = new ArrayList<>();
                root.get("responsibilities").forEach(n -> responsibilities.add(n.asText()));
                builder.responsibilities(responsibilities);
            }
            if (root.has("businessRules")) {
                List<String> rules = new ArrayList<>();
                root.get("businessRules").forEach(n -> rules.add(n.asText()));
                builder.businessRules(rules);
            }
            if (root.has("invariants")) {
                List<String> invariants = new ArrayList<>();
                root.get("invariants").forEach(n -> invariants.add(n.asText()));
                builder.invariants(invariants);
            }
            if (root.has("relatedConcepts")) {
                List<RelatedConcept> concepts = new ArrayList<>();
                for (JsonNode node : root.get("relatedConcepts")) {
                    RelatedConcept concept = new RelatedConcept();
                    concept.setName(node.has("name") ? node.get("name").asText() : "");
                    concept.setRelationship(node.has("relationship") ? node.get("relationship").asText() : "");
                    concepts.add(concept);
                }
                builder.relatedConcepts(concepts);
            }
            if (root.has("keyMethods")) {
                List<BusinessMethod> methods = new ArrayList<>();
                for (JsonNode node : root.get("keyMethods")) {
                    BusinessMethod method = new BusinessMethod();
                    method.setName(node.has("name") ? node.get("name").asText() : "");
                    method.setDescription(node.has("description") ? node.get("description").asText() : "");
                    method.setBusinessBehavior(node.has("businessBehavior") ? node.get("businessBehavior").asText() : "");
                    methods.add(method);
                }
                builder.keyMethods(methods);
            }
            
        } catch (Exception e) {
            logger.warn("解析LLM响应失败，使用基本信息: {}", e.getMessage());
            builder.businessDescription("无法解析业务含义");
            builder.domainContext(inferDomainContext(component));
        }

        return builder.build();
    }

    private String extractJson(String response) {
        // 尝试提取JSON块
        int start = response.indexOf("{");
        int end = response.lastIndexOf("}");
        
        if (start >= 0 && end > start) {
            return response.substring(start, end + 1);
        }
        
        // 尝试从代码块中提取
        if (response.contains("```json")) {
            start = response.indexOf("```json") + 7;
            end = response.indexOf("```", start);
            if (end > start) {
                return response.substring(start, end).trim();
            }
        }
        
        return response;
    }

    private DomainComponentSemantics buildBasicSemantics(ScannedDomainComponent component, String projectId) {
        return DomainComponentSemantics.builder()
                .componentId(UUID.randomUUID().toString())
                .className(component.getClassName())
                .fullyQualifiedName(component.getFullyQualifiedName())
                .packageName(component.getPackageName())
                .type(component.getType())
                .projectId(projectId)
                .filePath(component.getFilePath() != null ? component.getFilePath().toString() : null)
                .annotations(component.getAnnotations())
                .sourceCodeHash(component.getSourceCodeHash())
                .businessDescription("待分析")
                .domainContext(inferDomainContext(component))
                .build();
    }

    private String inferDomainContext(ScannedDomainComponent component) {
        if (component.getPackageName() == null) return "未知";
        
        // 从包名推断上下文
        String[] parts = component.getPackageName().split("\\.");
        for (int i = parts.length - 1; i >= 0; i--) {
            String part = parts[i];
            if (!part.equals("domain") && !part.equals("model") && !part.equals("entity") &&
                !part.equals("vo") && !part.equals("event") && !part.equals("service") &&
                !part.equals("repository") && !part.equals("aggregate")) {
                return capitalize(part);
            }
        }
        
        return "默认上下文";
    }

    private String capitalize(String str) {
        if (str == null || str.isEmpty()) return str;
        return str.substring(0, 1).toUpperCase() + str.substring(1);
    }

    private List<BoundedContextSemantics> inferBoundedContexts(List<DomainComponentSemantics> components) {
        // 按上下文分组
        Map<String, List<DomainComponentSemantics>> byContext = components.stream()
                .filter(c -> c.getDomainContext() != null)
                .collect(Collectors.groupingBy(DomainComponentSemantics::getDomainContext));
        
        List<BoundedContextSemantics> contexts = new ArrayList<>();
        
        for (Map.Entry<String, List<DomainComponentSemantics>> entry : byContext.entrySet()) {
            BoundedContextSemantics context = new BoundedContextSemantics();
            context.setName(entry.getKey());
            
            List<String> aggregates = new ArrayList<>();
            List<String> services = new ArrayList<>();
            
            for (DomainComponentSemantics comp : entry.getValue()) {
                if (comp.getType() == DomainComponentType.AGGREGATE_ROOT) {
                    aggregates.add(comp.getClassName());
                } else if (comp.getType() == DomainComponentType.DOMAIN_SERVICE) {
                    services.add(comp.getClassName());
                }
            }
            
            context.setAggregateRoots(aggregates);
            context.setDomainServices(services);
            
            // 生成上下文描述
            context.setDescription(String.format("包含 %d 个聚合根和 %d 个领域服务",
                    aggregates.size(), services.size()));
            
            contexts.add(context);
        }
        
        return contexts;
    }

    private List<ComponentRelationship> inferRelationships(List<DomainComponentSemantics> components, 
                                                           DomainScanResult scanResult) {
        List<ComponentRelationship> relationships = new ArrayList<>();
        
        // 从相关概念中提取关系
        for (DomainComponentSemantics comp : components) {
            for (RelatedConcept related : comp.getRelatedConcepts()) {
                ComponentRelationship rel = new ComponentRelationship();
                rel.setSourceComponent(comp.getClassName());
                rel.setTargetComponent(related.getName());
                rel.setDescription(related.getRelationship());
                
                // 推断关系类型
                String relationship = related.getRelationship().toLowerCase();
                if (relationship.contains("包含") || relationship.contains("contains")) {
                    rel.setType(ComponentRelationship.RelationshipType.CONTAINS);
                } else if (relationship.contains("引用") || relationship.contains("reference")) {
                    rel.setType(ComponentRelationship.RelationshipType.REFERENCES);
                } else if (relationship.contains("依赖") || relationship.contains("depend")) {
                    rel.setType(ComponentRelationship.RelationshipType.DEPENDS_ON);
                } else if (relationship.contains("发布") || relationship.contains("publish")) {
                    rel.setType(ComponentRelationship.RelationshipType.PUBLISHES);
                } else {
                    rel.setType(ComponentRelationship.RelationshipType.USES);
                }
                
                relationships.add(rel);
            }
        }
        
        return relationships;
    }

    private Map<String, List<String>> inferAggregateMembership(List<DomainComponentSemantics> components,
                                                                DomainScanResult scanResult) {
        Map<String, List<String>> membership = new HashMap<>();
        
        // 基于包结构和关系推断聚合成员
        List<DomainComponentSemantics> aggregateRoots = components.stream()
                .filter(c -> c.getType() == DomainComponentType.AGGREGATE_ROOT)
                .toList();
        
        for (DomainComponentSemantics aggregate : aggregateRoots) {
            List<String> members = new ArrayList<>();
            
            // 查找同包下的实体和值对象
            String aggregatePackage = aggregate.getPackageName();
            for (DomainComponentSemantics comp : components) {
                if (comp.getType() == DomainComponentType.ENTITY || 
                    comp.getType() == DomainComponentType.VALUE_OBJECT) {
                    if (comp.getPackageName() != null && 
                        comp.getPackageName().startsWith(aggregatePackage)) {
                        members.add(comp.getClassName());
                    }
                }
            }
            
            if (!members.isEmpty()) {
                membership.put(aggregate.getClassName(), members);
            }
        }
        
        return membership;
    }

    private <T> List<List<T>> partition(List<T> list, int size) {
        List<List<T>> partitions = new ArrayList<>();
        for (int i = 0; i < list.size(); i += size) {
            partitions.add(list.subList(i, Math.min(i + size, list.size())));
        }
        return partitions;
    }

    /**
     * 关闭分析器，释放资源
     */
    public void shutdown() {
        executorService.shutdown();
        try {
            if (!executorService.awaitTermination(60, TimeUnit.SECONDS)) {
                executorService.shutdownNow();
            }
        } catch (InterruptedException e) {
            executorService.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    /**
     * 清除缓存
     */
    public void clearCache() {
        cache.clear();
    }

    /**
     * 默认分析配置
     */
    public static class DefaultAnalyzerConfig implements AnalyzerConfig {
        private int batchSize = 10;
        private int concurrentRequests = 3;
        private boolean cacheEnabled = true;
        private String modelName = "default";

        @Override
        public int getBatchSize() {
            return batchSize;
        }

        public void setBatchSize(int batchSize) {
            this.batchSize = batchSize;
        }

        @Override
        public int getConcurrentRequests() {
            return concurrentRequests;
        }

        public void setConcurrentRequests(int concurrentRequests) {
            this.concurrentRequests = concurrentRequests;
        }

        @Override
        public boolean isCacheEnabled() {
            return cacheEnabled;
        }

        public void setCacheEnabled(boolean cacheEnabled) {
            this.cacheEnabled = cacheEnabled;
        }

        @Override
        public String getModelName() {
            return modelName;
        }

        public void setModelName(String modelName) {
            this.modelName = modelName;
        }
    }
}

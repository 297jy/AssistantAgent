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
package com.alibaba.assistant.agent.extension.ddd.tools;

import com.alibaba.assistant.agent.extension.ddd.analyzer.model.DomainComponentSemantics;
import com.alibaba.assistant.agent.extension.ddd.config.DDDExtensionProperties;
import com.alibaba.assistant.agent.extension.ddd.scanner.model.DomainComponentType;
import com.alibaba.assistant.agent.extension.ddd.store.DomainKnowledgeStore;
import com.alibaba.assistant.agent.extension.ddd.store.model.DomainComponentMatch;
import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.agent.tools.ToolContextConstants;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 领域知识检索工具 - DDD阶段一领域建模工具。
 *
 * <p>该工具专注于从向量数据库检索预索引的领域分析结果。
 * 预索引流程由{@code DomainIndexingService}在应用启动时自动完成，
 * 将项目中的领域组件用LLM分析后存入Qdrant向量数据库。
 *
 * <p>职责单一化设计：
 * <ul>
 * <li>本工具只负责<b>检索</b>向量数据库中的领域分析结果</li>
 * <li>项目代码扫描和索引由{@code DomainIndexingService}在应用启动时自动执行</li>
 * <li>如向量数据库中无数据，直接返回提示信息，不会实时扫描</li>
 * </ul>
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
public class LLMCodebaseScannerTool extends AbstractDDDCodeactTool {

    private static final Logger logger = LoggerFactory.getLogger(LLMCodebaseScannerTool.class);

    private static final String TOOL_NAME = "domain_knowledge_retriever";

    private static final String DESCRIPTION = """
            领域知识检索器 - 用于阶段一领域建模，从向量数据库检索预索引的领域分析结果。
            
            输入：
            - query: 领域查询描述（可选，用于语义检索，如"订单处理"、"支付流程"）
            - focus_areas: 重点分析领域（可选，如 ["订单", "支付"]）
            - component_types: 组件类型过滤（可选，如 ["AGGREGATE_ROOT", "ENTITY"]）
            - top_k: 返回结果数量（可选，默认20）
            
            输出：JSON格式的分析结果，包含每个类的：
            - domain: 所属领域
            - bounded_context: 限界上下文
            - component_type: 领域组件类型
            - responsibilities: 核心职责
            - business_rules: 业务规则
            - relationships: 与其他类的关系
            
            注意：
            - 项目标识自动从用户上下文中获取，无需手动指定
            - 项目代码扫描和索引在应用启动时自动完成，本工具仅用于检索
            - 如检索不到结果，请检查项目是否已配置自动索引
            
            使用场景：DDD阶段一领域建模，分析现有代码识别领域模型。
            """;

    private static final String INPUT_SCHEMA = """
            {
                "type": "object",
                "properties": {
                    "query": {
                        "type": "string",
                        "description": "领域查询描述，用于语义检索（如'订单处理流程'、'用户认证'等）"
                    },
                    "focus_areas": {
                        "type": "array",
                        "items": {"type": "string"},
                        "description": "重点分析的业务领域，如 ['订单', '支付', '库存']"
                    },
                    "component_types": {
                        "type": "array",
                        "items": {"type": "string"},
                        "description": "组件类型过滤，如 ['AGGREGATE_ROOT', 'ENTITY', 'DOMAIN_SERVICE']"
                    },
                    "top_k": {
                        "type": "integer",
                        "description": "返回结果数量，默认20"
                    }
                },
                "required": []
            }
            """;

    /**
     * 默认topK
     */
    private static final int DEFAULT_TOP_K = 20;

    private final DomainKnowledgeStore knowledgeStore;
    
    private final DDDExtensionProperties dddProperties;

    /**
     * 构造函数
     *
     * @param knowledgeStore 领域知识存储（向量数据库）
     */
    public LLMCodebaseScannerTool(DomainKnowledgeStore knowledgeStore) {
        this(knowledgeStore, null);
    }

    /**
     * 构造函数（支持配置注入）
     *
     * @param knowledgeStore 领域知识存储（向量数据库）
     * @param dddProperties DDD扩展配置（可选）
     */
    public LLMCodebaseScannerTool(DomainKnowledgeStore knowledgeStore, DDDExtensionProperties dddProperties) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA);
        this.knowledgeStore = knowledgeStore;
        this.dddProperties = dddProperties;
        
        if (knowledgeStore == null) {
            logger.warn("LLMCodebaseScannerTool#<init> 向量数据库未配置，检索功能将不可用");
        } else {
            logger.info("LLMCodebaseScannerTool#<init> 初始化领域知识检索器，向量库已配置");
        }
        
        if (dddProperties != null) {
            logger.info("LLMCodebaseScannerTool#<init> DDD配置已注入");
        }
    }

    @Override
    public DDDPhase getPhase() {
        return DDDPhase.PHASE_ONE_DOMAIN_MODELING;
    }

    @Override
    protected String doExecute(Map<String, Object> params, ToolContext toolContext) {
        // 从ToolContext中获取项目标识（由系统自动注入，而非大模型指定）
        String projectId = extractProjectId(toolContext);

        if (projectId == null || projectId.isBlank()) {
            return buildErrorResponse("无法确定项目标识。" +
                    "请确保ToolContext中包含project_id，或在配置中指定默认项目路径。");
        }

        logger.info("LLMCodebaseScannerTool#doExecute 使用项目标识={}", projectId);

        // 检查向量数据库是否可用
        if (knowledgeStore == null) {
            return buildErrorResponse("向量数据库未配置，无法检索领域分析结果。" +
                    "请确保已配置 spring.ai.alibaba.codeact.extension.ddd.vector-store.type=qdrant");
        }

        // 从向量库检索
        try {
            Map<String, Object> result = executeVectorRetrieval(params, projectId);
            if (result != null && !((List<?>) result.get("class_analyses")).isEmpty()) {
                logger.info("LLMCodebaseScannerTool#doExecute 从向量库检索成功，项目={}", projectId);
                return buildSuccessResponse(result);
            }
        } catch (Exception e) {
            logger.error("LLMCodebaseScannerTool#doExecute 向量库检索失败", e);
            return buildErrorResponse("向量库检索失败: " + e.getMessage());
        }

        // 向量库中无数据，返回提示信息
        return buildErrorResponse(String.format(
                "向量库中未找到项目[%s]的索引数据。" +
                "请确保：1) 已配置 llm-scanner.auto-index-on-startup=true；" +
                "2) 已配置 llm-scanner.index-project-path 指向项目路径；" +
                "3) 应用启动时已完成索引。",
                projectId));
    }

    /**
     * 从ToolContext中提取项目标识
     * 
     * <p>优先级顺序（按照用户需求）：
     * <ol>
     * <li>从用户请求中获取（通过ToolContext的project_id，由DDDToolContextInterceptor注入）</li>
     * <li>从OverAllState直接读取（如果没有使用拦截器）</li>
     * <li>从ToolContext的working_directory推断</li>
     * <li>从配置文件获取（dddProperties）</li>
     * <li>从系统属性获取</li>
     * <li>从环境变量获取</li>
     * <li>使用默认值</li>
     * </ol>
     */
    private String extractProjectId(ToolContext toolContext) {
        if (toolContext == null || toolContext.getContext() == null) {
            logger.warn("LLMCodebaseScannerTool#extractProjectId - ToolContext 为空");
            return extractProjectIdFromConfig();
        }

        // 1. 优先从ToolContext中直接获取（由 DDDToolContextInterceptor 注入）
        Object projectIdObj = toolContext.getContext().get("project_id");
        if (projectIdObj != null && !projectIdObj.toString().isBlank()) {
            String projectId = projectIdObj.toString();
            logger.info("LLMCodebaseScannerTool#extractProjectId 从用户请求(ToolContext)获取project_id: {}", projectId);
            return projectId;
        }

        // 2. 如果没有拦截器注入，尝试从 OverAllState 直接读取
        Object stateObj = toolContext.getContext().get(ToolContextConstants.AGENT_STATE_CONTEXT_KEY);
        if (stateObj instanceof OverAllState) {
            OverAllState state = (OverAllState) stateObj;
            Optional<String> projectIdOpt = state.value("project_id", String.class);
            if (projectIdOpt.isPresent()) {
                String projectId = projectIdOpt.get();
                logger.info("LLMCodebaseScannerTool#extractProjectId 从OverAllState获取project_id: {}", projectId);
                return projectId;
            }
            
            // 3. 尝试从 OverAllState 的工作目录推断
            Optional<String> workingDirOpt = state.value("working_directory", String.class);
            if (workingDirOpt.isPresent()) {
                String workingDir = workingDirOpt.get();
                int lastSlash = workingDir.lastIndexOf('/');
                if (lastSlash > 0) {
                    String projectId = workingDir.substring(lastSlash + 1);
                    logger.info("LLMCodebaseScannerTool#extractProjectId 从工作目录推断project_id: {}", projectId);
                    return projectId;
                }
            }
        }

        // 4. 尝试从 ToolContext 的工作目录推断（如果通过拦截器注入）
        Object workingDirObj = toolContext.getContext().get("working_directory");
        if (workingDirObj != null) {
            String workingDir = workingDirObj.toString();
            int lastSlash = workingDir.lastIndexOf('/');
            if (lastSlash > 0) {
                String projectId = workingDir.substring(lastSlash + 1);
                logger.info("LLMCodebaseScannerTool#extractProjectId 从工作目录推断project_id: {}", projectId);
                return projectId;
            }
        }

        // 5-7. 从配置、系统属性、环境变量获取
        return extractProjectIdFromConfig();
    }

    /**
     * 从配置文件、系统属性、环境变量中提取项目标识
     */
    private String extractProjectIdFromConfig() {

        // 1. 从配置文件获取
        if (dddProperties != null) {
            DDDExtensionProperties.LLMScannerConfig scannerConfig = dddProperties.getLlmScanner();
            if (scannerConfig != null) {
                String configProjectId = scannerConfig.getIndexProjectId();
                if (configProjectId != null && !configProjectId.isBlank()) {
                    logger.info("LLMCodebaseScannerTool#extractProjectIdFromConfig 从配置文件获取project_id: {}", configProjectId);
                    return configProjectId;
                }
            }
        }

        // 2. 尝试从系统属性获取
        String systemProjectId = System.getProperty("ddd.project.id");
        if (systemProjectId != null && !systemProjectId.isBlank()) {
            logger.info("LLMCodebaseScannerTool#extractProjectIdFromConfig 从系统属性获取project_id: {}", systemProjectId);
            return systemProjectId;
        }

        // 3. 尝试从环境变量获取
        String envProjectId = System.getenv("DDD_PROJECT_ID");
        if (envProjectId != null && !envProjectId.isBlank()) {
            logger.info("LLMCodebaseScannerTool#extractProjectIdFromConfig 从环境变量获取project_id: {}", envProjectId);
            return envProjectId;
        }

        // 4. 使用默认值
        logger.warn("LLMCodebaseScannerTool#extractProjectIdFromConfig 未能从任何来源获取project_id，使用默认值 'default'");
        return "default";
    }

    /**
     * 从向量库检索领域分析结果
     */
    private Map<String, Object> executeVectorRetrieval(Map<String, Object> params, String projectId) {
        String query = (String) params.get("query");
        @SuppressWarnings("unchecked")
        List<String> focusAreas = (List<String>) params.get("focus_areas");
        @SuppressWarnings("unchecked")
        List<String> componentTypes = (List<String>) params.get("component_types");
        Integer topK = (Integer) params.getOrDefault("top_k", DEFAULT_TOP_K);

        logger.info("LLMCodebaseScannerTool#executeVectorRetrieval 检索项目={}, query={}, topK={}",
                projectId, query, topK);

        List<DomainComponentMatch> matches;

        // 根据参数选择检索方式
        if (componentTypes != null && !componentTypes.isEmpty()) {
            // 按组件类型过滤检索
            List<DomainComponentType> types = componentTypes.stream()
                    .map(t -> {
                        try {
                            return DomainComponentType.valueOf(t);
                        } catch (IllegalArgumentException e) {
                            return null;
                        }
                    })
                    .filter(Objects::nonNull)
                    .collect(Collectors.toList());

            String searchQuery = query != null ? query : String.join(" ", focusAreas != null ? focusAreas : List.of("领域模型"));
            matches = knowledgeStore.searchByTypeFilter(searchQuery, projectId, types, topK);
        } else if (query != null && !query.isBlank()) {
            // 按查询语义检索
            matches = knowledgeStore.searchByDescription(query, projectId, topK);
        } else if (focusAreas != null && !focusAreas.isEmpty()) {
            // 按focus_areas检索
            String searchQuery = String.join(" ", focusAreas);
            matches = knowledgeStore.searchByDescription(searchQuery, projectId, topK);
        } else {
            // 获取项目所有组件
            List<DomainComponentSemantics> allComponents = knowledgeStore.findAllByProject(projectId);
            matches = allComponents.stream()
                    .limit(topK)
                    .map(s -> new DomainComponentMatch(s, 1.0, "全量获取"))
                    .collect(Collectors.toList());
        }

        if (matches.isEmpty()) {
            return null;
        }

        // 转换为输出格式
        return buildRetrievalResult(matches, projectId);
    }

    /**
     * 构建检索结果
     */
    private Map<String, Object> buildRetrievalResult(List<DomainComponentMatch> matches, String projectId) {
        Map<String, Object> result = new LinkedHashMap<>();
        List<Map<String, Object>> classAnalyses = new ArrayList<>();
        Map<String, List<String>> domainSummary = new LinkedHashMap<>();
        Map<String, List<String>> contextSummary = new LinkedHashMap<>();

        for (DomainComponentMatch match : matches) {
            DomainComponentSemantics semantics = match.getSemantics();

            Map<String, Object> analysis = new LinkedHashMap<>();
            analysis.put("class_name", semantics.getClassName());
            analysis.put("package_name", semantics.getPackageName());
            analysis.put("domain", semantics.getDomainContext());
            analysis.put("bounded_context", semantics.getDomainContext());
            analysis.put("component_type", semantics.getType() != null ? semantics.getType().name() : "UNKNOWN");
            analysis.put("business_description", semantics.getBusinessDescription());
            analysis.put("responsibilities", semantics.getResponsibilities());
            analysis.put("business_rules", semantics.getBusinessRules());
            analysis.put("invariants", semantics.getInvariants());
            analysis.put("similarity_score", match.getSimilarityScore());
            analysis.put("suggested_action", match.getSuggestedAction() != null ? match.getSuggestedAction().getLabel() : null);
            analysis.put("analysis_source", "QDRANT_RETRIEVAL");

            // 转换关键方法
            if (semantics.getKeyMethods() != null && !semantics.getKeyMethods().isEmpty()) {
                List<Map<String, String>> coreFunctions = semantics.getKeyMethods().stream()
                        .map(m -> {
                            Map<String, String> func = new LinkedHashMap<>();
                            func.put("name", m.getName());
                            func.put("description", m.getDescription());
                            return func;
                        })
                        .collect(Collectors.toList());
                analysis.put("core_functions", coreFunctions);
            }

            // 转换关联概念为relationships
            if (semantics.getRelatedConcepts() != null && !semantics.getRelatedConcepts().isEmpty()) {
                List<Map<String, String>> relationships = semantics.getRelatedConcepts().stream()
                        .map(c -> {
                            Map<String, String> rel = new LinkedHashMap<>();
                            rel.put("target", c.getName());
                            rel.put("type", c.getRelationship());
                            rel.put("description", c.getDescription());
                            return rel;
                        })
                        .collect(Collectors.toList());
                analysis.put("relationships", relationships);
            }

            classAnalyses.add(analysis);
            aggregateSummary(analysis, domainSummary, contextSummary);
        }

        result.put("class_analyses", classAnalyses);
        result.put("domain_summary", domainSummary);
        result.put("context_summary", contextSummary);
        result.put("statistics", generateStatistics(classAnalyses));
        result.put("modeling_suggestions", generateModelingSuggestions(classAnalyses, domainSummary));
        result.put("retrieval_info", Map.of(
                "project_id", projectId,
                "total_results", classAnalyses.size(),
                "source", "Qdrant向量数据库"
        ));

        return result;
    }

    /**
     * 聚合摘要信息
     */
    private void aggregateSummary(
            Map<String, Object> analysis,
            Map<String, List<String>> domainSummary,
            Map<String, List<String>> contextSummary) {

        String className = (String) analysis.get("class_name");
        String domain = (String) analysis.get("domain");
        String context = (String) analysis.get("bounded_context");

        domainSummary.computeIfAbsent(domain, k -> new ArrayList<>()).add(className);
        contextSummary.computeIfAbsent(context, k -> new ArrayList<>()).add(className);
    }

    private Map<String, Object> generateStatistics(List<Map<String, Object>> analyses) {
        Map<String, Object> stats = new LinkedHashMap<>();

        stats.put("total_classes", analyses.size());

        Map<String, Integer> byType = new LinkedHashMap<>();
        for (Map<String, Object> analysis : analyses) {
            String type = (String) analysis.getOrDefault("component_type", "UNKNOWN");
            byType.merge(type, 1, Integer::sum);
        }
        stats.put("by_component_type", byType);

        Map<String, Integer> byDomain = new LinkedHashMap<>();
        for (Map<String, Object> analysis : analyses) {
            String domain = (String) analysis.getOrDefault("domain", "未知");
            byDomain.merge(domain, 1, Integer::sum);
        }
        stats.put("by_domain", byDomain);

        Map<String, Integer> bySource = new LinkedHashMap<>();
        for (Map<String, Object> analysis : analyses) {
            String source = (String) analysis.getOrDefault("analysis_source", "UNKNOWN");
            bySource.merge(source, 1, Integer::sum);
        }
        stats.put("by_analysis_source", bySource);

        return stats;
    }

    private List<String> generateModelingSuggestions(
            List<Map<String, Object>> analyses,
            Map<String, List<String>> domainSummary) {

        List<String> suggestions = new ArrayList<>();

        long aggregateRootCount = analyses.stream()
                .filter(a -> "AGGREGATE_ROOT".equals(a.get("component_type")))
                .count();
        if (aggregateRootCount == 0) {
            suggestions.add("未识别到明确的聚合根，建议确认是否有实体应该作为聚合根");
        }

        if (domainSummary.size() == 1) {
            suggestions.add("所有类属于单一领域，如果业务复杂度较高，建议考虑划分限界上下文");
        } else if (domainSummary.size() > 5) {
            suggestions.add("识别到较多领域(" + domainSummary.size() + "个)，建议检查是否存在过度拆分");
        }

        long entityWithNoRelations = analyses.stream()
                .filter(a -> "ENTITY".equals(a.get("component_type")))
                .filter(a -> {
                    List<?> rels = (List<?>) a.get("relationships");
                    return rels == null || rels.isEmpty();
                })
                .count();
        if (entityWithNoRelations > 0) {
            suggestions.add("有 " + entityWithNoRelations + " 个实体没有明确的关联关系，建议检查是否应归入某个聚合");
        }

        if (suggestions.isEmpty()) {
            suggestions.add("代码结构清晰，建议基于分析结果进行领域建模讨论");
        }

        return suggestions;
    }

    /**
     * 检查向量库是否已配置
     */
    public boolean hasKnowledgeStore() {
        return knowledgeStore != null;
    }

    @Override
    protected String getInputSchemaJson() {
        return INPUT_SCHEMA;
    }
}

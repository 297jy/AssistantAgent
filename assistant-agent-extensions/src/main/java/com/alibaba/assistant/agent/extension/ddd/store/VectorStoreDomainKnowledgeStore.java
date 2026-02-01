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
package com.alibaba.assistant.agent.extension.ddd.store;

import com.alibaba.assistant.agent.extension.ddd.analyzer.model.DomainComponentSemantics;
import com.alibaba.assistant.agent.extension.ddd.scanner.model.DomainComponentType;
import com.alibaba.assistant.agent.extension.ddd.store.model.DomainComponentMatch;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 基于Spring AI VectorStore的领域知识存储实现。
 *
 * <p>支持接入多种向量数据库：
 * <ul>
 * <li>阿里云AnalyticDB</li>
 * <li>Milvus</li>
 * <li>Pinecone</li>
 * <li>Chroma</li>
 * <li>Redis</li>
 * </ul>
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
public class VectorStoreDomainKnowledgeStore implements DomainKnowledgeStore {

    private static final Logger logger = LoggerFactory.getLogger(VectorStoreDomainKnowledgeStore.class);

    private static final String METADATA_COMPONENT_ID = "componentId";
    private static final String METADATA_CLASS_NAME = "className";
    private static final String METADATA_FQN = "fullyQualifiedName";
    private static final String METADATA_PACKAGE_NAME = "packageName";
    private static final String METADATA_PROJECT_ID = "projectId";
    private static final String METADATA_COMPONENT_TYPE = "componentType";
    private static final String METADATA_DOMAIN_CONTEXT = "domainContext";
    private static final String METADATA_SOURCE_HASH = "sourceCodeHash";
    private static final String METADATA_SEMANTICS_JSON = "semanticsJson";

    private final VectorStore vectorStore;
    private final ObjectMapper objectMapper;
    
    /**
     * 本地索引（用于精确查询）
     */
    private final Map<String, String> classNameIndex = new ConcurrentHashMap<>();
    private final Map<String, String> fqnIndex = new ConcurrentHashMap<>();
    private final Map<String, Set<String>> projectIndex = new ConcurrentHashMap<>();

    public VectorStoreDomainKnowledgeStore(VectorStore vectorStore) {
        this.vectorStore = vectorStore;
        this.objectMapper = new ObjectMapper();
    }

    @Override
    public void store(DomainComponentSemantics semantics) {
        if (semantics == null || semantics.getComponentId() == null) {
            throw new IllegalArgumentException("semantics and componentId cannot be null");
        }

        // 确保有embedding文本
        if (semantics.getEmbeddingText() == null) {
            semantics.generateEmbeddingText();
        }

        try {
            // 构建Document
            Document document = buildDocument(semantics);
            
            // 存入向量数据库
            vectorStore.add(List.of(document));
            
            // 更新本地索引
            updateLocalIndex(semantics);
            
            logger.debug("存储组件语义到向量数据库: {}", semantics.getClassName());
            
        } catch (Exception e) {
            logger.error("存储组件语义失败: {}", semantics.getClassName(), e);
            throw new RuntimeException("Failed to store component semantics", e);
        }
    }

    @Override
    public void storeAll(List<DomainComponentSemantics> semanticsList) {
        if (semanticsList == null || semanticsList.isEmpty()) {
            return;
        }

        try {
            List<Document> documents = new ArrayList<>();
            
            for (DomainComponentSemantics semantics : semanticsList) {
                if (semantics.getEmbeddingText() == null) {
                    semantics.generateEmbeddingText();
                }
                documents.add(buildDocument(semantics));
                updateLocalIndex(semantics);
            }
            
            // 批量存入向量数据库
            vectorStore.add(documents);
            
            logger.info("批量存储 {} 个组件语义到向量数据库", semanticsList.size());
            
        } catch (Exception e) {
            logger.error("批量存储组件语义失败", e);
            throw new RuntimeException("Failed to store component semantics batch", e);
        }
    }

    @Override
    public List<DomainComponentMatch> searchByDescription(String businessDescription, int topK) {
        return searchByDescription(businessDescription, null, topK);
    }

    @Override
    public List<DomainComponentMatch> searchByDescription(String businessDescription, String projectId, int topK) {
        if (businessDescription == null || businessDescription.isBlank()) {
            return Collections.emptyList();
        }

        try {
            SearchRequest.Builder requestBuilder = SearchRequest.builder()
                    .query(businessDescription)
                    .topK(topK);
            
            // 如果指定了项目ID，添加过滤条件
            if (projectId != null) {
                FilterExpressionBuilder builder = new FilterExpressionBuilder();
                requestBuilder.filterExpression(
                        builder.eq(METADATA_PROJECT_ID, projectId).build()
                );
            }
            
            List<Document> results = vectorStore.similaritySearch(requestBuilder.build());
            
            return results.stream()
                    .map(this::documentToMatch)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toList());
                    
        } catch (Exception e) {
            logger.error("搜索组件语义失败: {}", businessDescription, e);
            return Collections.emptyList();
        }
    }

    @Override
    public List<DomainComponentMatch> searchByRequirement(String requirement, String projectId, int topK) {
        // 可以对需求进行预处理，提取关键词等
        return searchByDescription(requirement, projectId, topK);
    }

    @Override
    public List<DomainComponentMatch> searchByTypeFilter(String query, String projectId, 
                                                          List<DomainComponentType> types, int topK) {
        if (query == null || query.isBlank() || types == null || types.isEmpty()) {
            return Collections.emptyList();
        }

        try {
            FilterExpressionBuilder builder = new FilterExpressionBuilder();
            
            // 构建类型过滤条件
            List<String> typeNames = types.stream()
                    .map(Enum::name)
                    .collect(Collectors.toList());
            
            var filterExpression = builder.and(
                    builder.eq(METADATA_PROJECT_ID, projectId),
                    builder.in(METADATA_COMPONENT_TYPE, typeNames)
            ).build();
            
            SearchRequest request = SearchRequest.builder()
                    .query(query)
                    .topK(topK)
                    .filterExpression(filterExpression)
                    .build();
            
            List<Document> results = vectorStore.similaritySearch(request);
            
            return results.stream()
                    .map(this::documentToMatch)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toList());
                    
        } catch (Exception e) {
            logger.error("按类型过滤搜索失败", e);
            return Collections.emptyList();
        }
    }

    @Override
    public Optional<DomainComponentSemantics> findByClassName(String className, String projectId) {
        String componentId = classNameIndex.get(projectId + ":" + className);
        if (componentId != null) {
            return findById(componentId);
        }
        
        // 如果本地索引没有，尝试从向量数据库搜索
        try {
            FilterExpressionBuilder builder = new FilterExpressionBuilder();
            var filterExpression = builder.and(
                    builder.eq(METADATA_PROJECT_ID, projectId),
                    builder.eq(METADATA_CLASS_NAME, className)
            ).build();
            
            SearchRequest request = SearchRequest.builder()
                    .query(className)
                    .topK(1)
                    .filterExpression(filterExpression)
                    .build();
            
            List<Document> results = vectorStore.similaritySearch(request);
            
            if (!results.isEmpty()) {
                return Optional.ofNullable(documentToSemantics(results.get(0)));
            }
        } catch (Exception e) {
            logger.warn("按类名查找失败: {}", className, e);
        }
        
        return Optional.empty();
    }

    @Override
    public Optional<DomainComponentSemantics> findByFullyQualifiedName(String fullyQualifiedName, String projectId) {
        String componentId = fqnIndex.get(projectId + ":" + fullyQualifiedName);
        if (componentId != null) {
            return findById(componentId);
        }
        return Optional.empty();
    }

    @Override
    public Optional<DomainComponentSemantics> findById(String componentId) {
        if (componentId == null) {
            return Optional.empty();
        }
        
        try {
            FilterExpressionBuilder builder = new FilterExpressionBuilder();
            SearchRequest request = SearchRequest.builder()
                    .query("")
                    .topK(1)
                    .filterExpression(builder.eq(METADATA_COMPONENT_ID, componentId).build())
                    .build();
            
            List<Document> results = vectorStore.similaritySearch(request);
            
            if (!results.isEmpty()) {
                return Optional.ofNullable(documentToSemantics(results.get(0)));
            }
        } catch (Exception e) {
            logger.warn("按ID查找失败: {}", componentId, e);
        }
        
        return Optional.empty();
    }

    @Override
    public List<DomainComponentSemantics> findAllByProject(String projectId) {
        if (projectId == null) {
            return Collections.emptyList();
        }
        
        try {
            FilterExpressionBuilder builder = new FilterExpressionBuilder();
            SearchRequest request = SearchRequest.builder()
                    .query("")
                    .topK(1000) // 假设单个项目不超过1000个组件
                    .filterExpression(builder.eq(METADATA_PROJECT_ID, projectId).build())
                    .build();
            
            List<Document> results = vectorStore.similaritySearch(request);
            
            return results.stream()
                    .map(this::documentToSemantics)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toList());
                    
        } catch (Exception e) {
            logger.error("获取项目所有组件失败: {}", projectId, e);
            return Collections.emptyList();
        }
    }

    @Override
    public void update(DomainComponentSemantics semantics) {
        if (semantics == null || semantics.getComponentId() == null) {
            return;
        }
        
        // 删除旧记录
        delete(semantics.getComponentId());
        
        // 存储新记录
        store(semantics);
    }

    @Override
    public void delete(String componentId) {
        if (componentId == null) {
            return;
        }
        
        try {
            // 从向量数据库删除
            vectorStore.delete(List.of(componentId));
            
            // 清理本地索引（需要先找到对应的记录）
            // 这里简化处理，实际应用中可能需要维护反向索引
            
            logger.debug("删除组件语义: {}", componentId);
            
        } catch (Exception e) {
            logger.error("删除组件语义失败: {}", componentId, e);
        }
    }

    @Override
    public void deleteByProject(String projectId) {
        if (projectId == null) {
            return;
        }
        
        Set<String> componentIds = projectIndex.remove(projectId);
        if (componentIds != null && !componentIds.isEmpty()) {
            try {
                vectorStore.delete(new ArrayList<>(componentIds));
                
                // 清理本地索引
                classNameIndex.entrySet().removeIf(e -> e.getKey().startsWith(projectId + ":"));
                fqnIndex.entrySet().removeIf(e -> e.getKey().startsWith(projectId + ":"));
                
                logger.info("删除项目 {} 的所有组件语义", projectId);
                
            } catch (Exception e) {
                logger.error("删除项目组件语义失败: {}", projectId, e);
            }
        }
    }

    @Override
    public boolean needsUpdate(String className, String projectId, String sourceCodeHash) {
        Optional<DomainComponentSemantics> existing = findByClassName(className, projectId);
        if (existing.isEmpty()) {
            return true;
        }
        
        String existingHash = existing.get().getSourceCodeHash();
        return !Objects.equals(existingHash, sourceCodeHash);
    }

    @Override
    public StoreStatistics getStatistics() {
        // 向量数据库通常不提供直接的统计接口，这里返回本地索引的统计
        return new StoreStatistics() {
            @Override
            public long getTotalComponents() {
                return classNameIndex.size();
            }

            @Override
            public long getProjectCount() {
                return projectIndex.size();
            }

            @Override
            public Map<DomainComponentType, Long> getCountByType() {
                // 简化实现，返回空Map
                return Collections.emptyMap();
            }
        };
    }

    // ============ 私有方法 ============

    private Document buildDocument(DomainComponentSemantics semantics) throws JsonProcessingException {
        Map<String, Object> metadata = new HashMap<>();
        metadata.put(METADATA_COMPONENT_ID, semantics.getComponentId());
        metadata.put(METADATA_CLASS_NAME, semantics.getClassName());
        metadata.put(METADATA_FQN, semantics.getFullyQualifiedName());
        metadata.put(METADATA_PACKAGE_NAME, semantics.getPackageName());
        metadata.put(METADATA_PROJECT_ID, semantics.getProjectId());
        metadata.put(METADATA_COMPONENT_TYPE, semantics.getType() != null ? semantics.getType().name() : null);
        metadata.put(METADATA_DOMAIN_CONTEXT, semantics.getDomainContext());
        metadata.put(METADATA_SOURCE_HASH, semantics.getSourceCodeHash());
        metadata.put(METADATA_SEMANTICS_JSON, objectMapper.writeValueAsString(semantics));

        return new Document(
                semantics.getComponentId(),
                semantics.getEmbeddingText(),
                metadata
        );
    }

    private void updateLocalIndex(DomainComponentSemantics semantics) {
        String projectId = semantics.getProjectId();
        String componentId = semantics.getComponentId();
        
        if (projectId != null) {
            projectIndex.computeIfAbsent(projectId, k -> ConcurrentHashMap.newKeySet()).add(componentId);
            
            if (semantics.getClassName() != null) {
                classNameIndex.put(projectId + ":" + semantics.getClassName(), componentId);
            }
            
            if (semantics.getFullyQualifiedName() != null) {
                fqnIndex.put(projectId + ":" + semantics.getFullyQualifiedName(), componentId);
            }
        }
    }

    private DomainComponentMatch documentToMatch(Document document) {
        try {
            DomainComponentSemantics semantics = documentToSemantics(document);
            if (semantics == null) {
                return null;
            }
            
            // 获取相似度分数（如果Document有的话）
            double score = 0.8; // 默认分数
            if (document.getMetadata().containsKey("score")) {
                score = ((Number) document.getMetadata().get("score")).doubleValue();
            }
            
            return new DomainComponentMatch(semantics, score, "向量相似度匹配");
            
        } catch (Exception e) {
            logger.warn("转换Document到Match失败", e);
            return null;
        }
    }

    private DomainComponentSemantics documentToSemantics(Document document) {
        try {
            String json = (String) document.getMetadata().get(METADATA_SEMANTICS_JSON);
            if (json != null) {
                return objectMapper.readValue(json, DomainComponentSemantics.class);
            }
            
            // 如果没有完整JSON，从metadata重建基本信息
            return DomainComponentSemantics.builder()
                    .componentId((String) document.getMetadata().get(METADATA_COMPONENT_ID))
                    .className((String) document.getMetadata().get(METADATA_CLASS_NAME))
                    .fullyQualifiedName((String) document.getMetadata().get(METADATA_FQN))
                    .packageName((String) document.getMetadata().get(METADATA_PACKAGE_NAME))
                    .projectId((String) document.getMetadata().get(METADATA_PROJECT_ID))
                    .domainContext((String) document.getMetadata().get(METADATA_DOMAIN_CONTEXT))
                    .sourceCodeHash((String) document.getMetadata().get(METADATA_SOURCE_HASH))
                    .embeddingText(document.getText())
                    .build();
                    
        } catch (Exception e) {
            logger.warn("转换Document到Semantics失败", e);
            return null;
        }
    }
}

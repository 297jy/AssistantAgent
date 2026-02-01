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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.embedding.EmbeddingModel;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 基于内存的领域知识存储实现。
 *
 * <p>使用简单的向量相似度计算实现语义搜索。
 * 适用于开发测试环境或小规模项目。
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
public class InMemoryDomainKnowledgeStore implements DomainKnowledgeStore {

    private static final Logger logger = LoggerFactory.getLogger(InMemoryDomainKnowledgeStore.class);

    /**
     * 组件存储 (componentId -> DomainComponentSemantics)
     */
    private final Map<String, DomainComponentSemantics> componentStore = new ConcurrentHashMap<>();
    
    /**
     * 项目索引 (projectId -> Set<componentId>)
     */
    private final Map<String, Set<String>> projectIndex = new ConcurrentHashMap<>();
    
    /**
     * 类名索引 (projectId:className -> componentId)
     */
    private final Map<String, String> classNameIndex = new ConcurrentHashMap<>();
    
    /**
     * 全限定名索引 (projectId:fqn -> componentId)
     */
    private final Map<String, String> fqnIndex = new ConcurrentHashMap<>();

    /**
     * Embedding模型（可选，如果为空则使用简单文本匹配）
     */
    private final EmbeddingModel embeddingModel;

    public InMemoryDomainKnowledgeStore() {
        this(null);
    }

    public InMemoryDomainKnowledgeStore(EmbeddingModel embeddingModel) {
        this.embeddingModel = embeddingModel;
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

        // 生成embedding向量（如果有embedding模型）
        if (embeddingModel != null && semantics.getEmbeddingVector() == null) {
            try {
                float[] vector = embeddingModel.embed(semantics.getEmbeddingText());
                semantics.setEmbeddingVector(vector);
            } catch (Exception e) {
                logger.warn("生成embedding向量失败: {}", e.getMessage());
            }
        }

        String componentId = semantics.getComponentId();
        String projectId = semantics.getProjectId();
        
        // 存储组件
        componentStore.put(componentId, semantics);
        
        // 更新项目索引
        if (projectId != null) {
            projectIndex.computeIfAbsent(projectId, k -> ConcurrentHashMap.newKeySet()).add(componentId);
        }
        
        // 更新类名索引
        if (semantics.getClassName() != null && projectId != null) {
            classNameIndex.put(projectId + ":" + semantics.getClassName(), componentId);
        }
        
        // 更新全限定名索引
        if (semantics.getFullyQualifiedName() != null && projectId != null) {
            fqnIndex.put(projectId + ":" + semantics.getFullyQualifiedName(), componentId);
        }

        logger.debug("存储组件语义: {}", semantics.getClassName());
    }

    @Override
    public void storeAll(List<DomainComponentSemantics> semanticsList) {
        for (DomainComponentSemantics semantics : semanticsList) {
            store(semantics);
        }
        logger.info("批量存储 {} 个组件语义", semanticsList.size());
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

        Collection<DomainComponentSemantics> candidates;
        if (projectId != null) {
            Set<String> componentIds = projectIndex.get(projectId);
            if (componentIds == null || componentIds.isEmpty()) {
                return Collections.emptyList();
            }
            candidates = componentIds.stream()
                    .map(componentStore::get)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toList());
        } else {
            candidates = componentStore.values();
        }

        return searchInternal(businessDescription, candidates, topK);
    }

    @Override
    public List<DomainComponentMatch> searchByRequirement(String requirement, String projectId, int topK) {
        // 需求搜索与描述搜索类似，但可以添加额外的处理逻辑
        return searchByDescription(requirement, projectId, topK);
    }

    @Override
    public List<DomainComponentMatch> searchByTypeFilter(String query, String projectId, 
                                                          List<DomainComponentType> types, int topK) {
        if (query == null || query.isBlank() || types == null || types.isEmpty()) {
            return Collections.emptyList();
        }

        Set<DomainComponentType> typeSet = new HashSet<>(types);
        
        Collection<DomainComponentSemantics> candidates;
        if (projectId != null) {
            Set<String> componentIds = projectIndex.get(projectId);
            if (componentIds == null || componentIds.isEmpty()) {
                return Collections.emptyList();
            }
            candidates = componentIds.stream()
                    .map(componentStore::get)
                    .filter(Objects::nonNull)
                    .filter(c -> typeSet.contains(c.getType()))
                    .collect(Collectors.toList());
        } else {
            candidates = componentStore.values().stream()
                    .filter(c -> typeSet.contains(c.getType()))
                    .collect(Collectors.toList());
        }

        return searchInternal(query, candidates, topK);
    }

    @Override
    public Optional<DomainComponentSemantics> findByClassName(String className, String projectId) {
        if (className == null || projectId == null) {
            return Optional.empty();
        }
        String componentId = classNameIndex.get(projectId + ":" + className);
        return componentId != null ? Optional.ofNullable(componentStore.get(componentId)) : Optional.empty();
    }

    @Override
    public Optional<DomainComponentSemantics> findByFullyQualifiedName(String fullyQualifiedName, String projectId) {
        if (fullyQualifiedName == null || projectId == null) {
            return Optional.empty();
        }
        String componentId = fqnIndex.get(projectId + ":" + fullyQualifiedName);
        return componentId != null ? Optional.ofNullable(componentStore.get(componentId)) : Optional.empty();
    }

    @Override
    public Optional<DomainComponentSemantics> findById(String componentId) {
        if (componentId == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(componentStore.get(componentId));
    }

    @Override
    public List<DomainComponentSemantics> findAllByProject(String projectId) {
        if (projectId == null) {
            return Collections.emptyList();
        }
        Set<String> componentIds = projectIndex.get(projectId);
        if (componentIds == null || componentIds.isEmpty()) {
            return Collections.emptyList();
        }
        return componentIds.stream()
                .map(componentStore::get)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
    }

    @Override
    public void update(DomainComponentSemantics semantics) {
        if (semantics == null || semantics.getComponentId() == null) {
            return;
        }
        
        // 先删除旧索引
        DomainComponentSemantics old = componentStore.get(semantics.getComponentId());
        if (old != null) {
            String oldProjectId = old.getProjectId();
            if (oldProjectId != null && old.getClassName() != null) {
                classNameIndex.remove(oldProjectId + ":" + old.getClassName());
            }
            if (oldProjectId != null && old.getFullyQualifiedName() != null) {
                fqnIndex.remove(oldProjectId + ":" + old.getFullyQualifiedName());
            }
        }
        
        // 重新存储
        store(semantics);
    }

    @Override
    public void delete(String componentId) {
        if (componentId == null) {
            return;
        }
        
        DomainComponentSemantics semantics = componentStore.remove(componentId);
        if (semantics != null) {
            String projectId = semantics.getProjectId();
            
            // 从项目索引中移除
            if (projectId != null) {
                Set<String> projectComponents = projectIndex.get(projectId);
                if (projectComponents != null) {
                    projectComponents.remove(componentId);
                }
            }
            
            // 从类名索引中移除
            if (projectId != null && semantics.getClassName() != null) {
                classNameIndex.remove(projectId + ":" + semantics.getClassName());
            }
            
            // 从全限定名索引中移除
            if (projectId != null && semantics.getFullyQualifiedName() != null) {
                fqnIndex.remove(projectId + ":" + semantics.getFullyQualifiedName());
            }
        }
    }

    @Override
    public void deleteByProject(String projectId) {
        if (projectId == null) {
            return;
        }
        
        Set<String> componentIds = projectIndex.remove(projectId);
        if (componentIds != null) {
            for (String componentId : componentIds) {
                DomainComponentSemantics semantics = componentStore.remove(componentId);
                if (semantics != null) {
                    if (semantics.getClassName() != null) {
                        classNameIndex.remove(projectId + ":" + semantics.getClassName());
                    }
                    if (semantics.getFullyQualifiedName() != null) {
                        fqnIndex.remove(projectId + ":" + semantics.getFullyQualifiedName());
                    }
                }
            }
        }
        
        logger.info("删除项目 {} 的所有组件语义", projectId);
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
        return new StoreStatistics() {
            @Override
            public long getTotalComponents() {
                return componentStore.size();
            }

            @Override
            public long getProjectCount() {
                return projectIndex.size();
            }

            @Override
            public Map<DomainComponentType, Long> getCountByType() {
                return componentStore.values().stream()
                        .filter(c -> c.getType() != null)
                        .collect(Collectors.groupingBy(
                                DomainComponentSemantics::getType,
                                Collectors.counting()
                        ));
            }
        };
    }

    // ============ 私有方法 ============

    private List<DomainComponentMatch> searchInternal(String query, Collection<DomainComponentSemantics> candidates, int topK) {
        List<ScoredComponent> scoredComponents = new ArrayList<>();
        
        // 如果有embedding模型，使用向量相似度
        float[] queryVector = null;
        if (embeddingModel != null) {
            try {
                queryVector = embeddingModel.embed(query);
            } catch (Exception e) {
                logger.warn("生成查询向量失败，使用文本匹配: {}", e.getMessage());
            }
        }

        for (DomainComponentSemantics component : candidates) {
            double score;
            String reason;
            
            if (queryVector != null && component.getEmbeddingVector() != null) {
                // 向量相似度
                score = cosineSimilarity(queryVector, component.getEmbeddingVector());
                reason = "向量相似度匹配";
            } else {
                // 文本相似度（基于关键词匹配）
                score = textSimilarity(query, component);
                reason = "文本相似度匹配";
            }
            
            if (score > 0.3) { // 相似度阈值
                scoredComponents.add(new ScoredComponent(component, score, reason));
            }
        }

        // 按分数排序并返回topK
        return scoredComponents.stream()
                .sorted((a, b) -> Double.compare(b.score, a.score))
                .limit(topK)
                .map(sc -> new DomainComponentMatch(sc.semantics, sc.score, sc.reason))
                .collect(Collectors.toList());
    }

    private double cosineSimilarity(float[] a, float[] b) {
        if (a == null || b == null || a.length != b.length) {
            return 0.0;
        }
        
        double dotProduct = 0.0;
        double normA = 0.0;
        double normB = 0.0;
        
        for (int i = 0; i < a.length; i++) {
            dotProduct += a[i] * b[i];
            normA += a[i] * a[i];
            normB += b[i] * b[i];
        }
        
        if (normA == 0 || normB == 0) {
            return 0.0;
        }
        
        return dotProduct / (Math.sqrt(normA) * Math.sqrt(normB));
    }

    private double textSimilarity(String query, DomainComponentSemantics component) {
        if (query == null || component == null) {
            return 0.0;
        }
        
        String queryLower = query.toLowerCase();
        String[] queryTerms = queryLower.split("\\s+");
        
        double score = 0.0;
        int matchCount = 0;
        
        // 检查类名匹配
        if (component.getClassName() != null) {
            String classNameLower = component.getClassName().toLowerCase();
            for (String term : queryTerms) {
                if (classNameLower.contains(term)) {
                    score += 0.4;
                    matchCount++;
                }
            }
        }
        
        // 检查业务描述匹配
        if (component.getBusinessDescription() != null) {
            String descLower = component.getBusinessDescription().toLowerCase();
            for (String term : queryTerms) {
                if (descLower.contains(term)) {
                    score += 0.3;
                    matchCount++;
                }
            }
        }
        
        // 检查职责匹配
        for (String responsibility : component.getResponsibilities()) {
            String respLower = responsibility.toLowerCase();
            for (String term : queryTerms) {
                if (respLower.contains(term)) {
                    score += 0.2;
                    matchCount++;
                }
            }
        }
        
        // 检查上下文匹配
        if (component.getDomainContext() != null) {
            String contextLower = component.getDomainContext().toLowerCase();
            for (String term : queryTerms) {
                if (contextLower.contains(term)) {
                    score += 0.1;
                    matchCount++;
                }
            }
        }
        
        // 归一化分数
        return Math.min(1.0, score / Math.max(1, queryTerms.length));
    }

    private static class ScoredComponent {
        DomainComponentSemantics semantics;
        double score;
        String reason;

        ScoredComponent(DomainComponentSemantics semantics, double score, String reason) {
            this.semantics = semantics;
            this.score = score;
            this.reason = reason;
        }
    }
}

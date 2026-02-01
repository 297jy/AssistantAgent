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
import io.qdrant.client.QdrantClient;
import io.qdrant.client.QdrantGrpcClient;
import io.qdrant.client.grpc.Collections.Distance;
import io.qdrant.client.grpc.Collections.VectorParams;
import io.qdrant.client.grpc.Common.Filter;
import io.qdrant.client.grpc.Points;
import io.qdrant.client.grpc.Points.PointStruct;
import io.qdrant.client.grpc.Points.ScoredPoint;
import io.qdrant.client.grpc.Points.SearchPoints;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.embedding.EmbeddingModel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import static io.qdrant.client.PointIdFactory.id;
import static io.qdrant.client.ValueFactory.value;
import static io.qdrant.client.VectorsFactory.vectors;
import static io.qdrant.client.ConditionFactory.matchKeyword;
import static io.qdrant.client.ConditionFactory.matchKeywords;

/**
 * 基于Qdrant原生客户端的领域知识存储实现。
 *
 * <p>专门为LLMCodebaseScannerTool的分析结果设计，支持：
 * <ul>
 * <li>存储LLM分析的领域语义信息</li>
 * <li>基于语义相似度检索领域组件</li>
 * <li>增量索引（基于源码哈希检测变更）</li>
 * <li>按项目ID、组件类型等元数据过滤</li>
 * </ul>
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
public class QdrantDomainKnowledgeStore implements DomainKnowledgeStore {

    private static final Logger logger = LoggerFactory.getLogger(QdrantDomainKnowledgeStore.class);

    // Metadata键定义
    private static final String METADATA_COMPONENT_ID = "componentId";
    private static final String METADATA_CLASS_NAME = "className";
    private static final String METADATA_FQN = "fullyQualifiedName";
    private static final String METADATA_PACKAGE_NAME = "packageName";
    private static final String METADATA_PROJECT_ID = "projectId";
    private static final String METADATA_COMPONENT_TYPE = "componentType";
    private static final String METADATA_DOMAIN = "domain";
    private static final String METADATA_BOUNDED_CONTEXT = "boundedContext";
    private static final String METADATA_SOURCE_HASH = "sourceCodeHash";
    private static final String METADATA_FILE_PATH = "filePath";
    private static final String METADATA_SEMANTICS_JSON = "semanticsJson";
    private static final String METADATA_ANALYSIS_SOURCE = "analysisSource";
    private static final String METADATA_EMBEDDING_TEXT = "embeddingText";

    private final QdrantClient qdrantClient;
    private final EmbeddingModel embeddingModel;
    private final ObjectMapper objectMapper;
    private final double similarityThreshold;
    private final String collectionName;
    private final int vectorDimension;

    /**
     * 本地索引（用于快速精确查询和去重）
     */
    private final Map<String, String> classNameIndex = new ConcurrentHashMap<>();
    private final Map<String, String> fqnIndex = new ConcurrentHashMap<>();
    private final Map<String, Set<String>> projectIndex = new ConcurrentHashMap<>();
    private final Map<String, String> sourceHashIndex = new ConcurrentHashMap<>();

    /**
     * 构造函数
     *
     * @param host             Qdrant服务地址
     * @param port             Qdrant GRPC端口
     * @param collectionName   集合名称
     * @param embeddingModel   嵌入模型
     * @param vectorDimension  向量维度
     * @param similarityThreshold 相似度阈值
     */
    public QdrantDomainKnowledgeStore(String host, int port, String collectionName,
                                       EmbeddingModel embeddingModel, int vectorDimension,
                                       double similarityThreshold) {
        this.qdrantClient = new QdrantClient(
                QdrantGrpcClient.newBuilder(host, port, false).build()
        );
        this.embeddingModel = embeddingModel;
        this.collectionName = collectionName;
        this.vectorDimension = vectorDimension;
        this.similarityThreshold = similarityThreshold;
        this.objectMapper = new ObjectMapper();

        // 初始化集合
        initializeCollection();

        logger.info("QdrantDomainKnowledgeStore#<init> 初始化Qdrant领域知识存储, host={}, port={}, collection={}, vectorDim={}, similarityThreshold={}",
                host, port, collectionName, vectorDimension, similarityThreshold);
    }

    /**
     * 带API Key的构造函数
     */
    public QdrantDomainKnowledgeStore(String host, int port, String apiKey, String collectionName,
                                       EmbeddingModel embeddingModel, int vectorDimension,
                                       double similarityThreshold) {
        QdrantGrpcClient.Builder builder = QdrantGrpcClient.newBuilder(host, port, false);
        if (apiKey != null && !apiKey.isBlank()) {
            builder.withApiKey(apiKey);
        }
        this.qdrantClient = new QdrantClient(builder.build());
        this.embeddingModel = embeddingModel;
        this.collectionName = collectionName;
        this.vectorDimension = vectorDimension;
        this.similarityThreshold = similarityThreshold;
        this.objectMapper = new ObjectMapper();

        // 初始化集合
        initializeCollection();

        logger.info("QdrantDomainKnowledgeStore#<init> 初始化Qdrant领域知识存储(带API Key), host={}, port={}, collection={}",
                host, port, collectionName);
    }

    /**
     * 初始化Qdrant集合
     */
    private void initializeCollection() {
        try {
            // 检查集合是否存在
            boolean exists = qdrantClient.collectionExistsAsync(collectionName).get();
            if (!exists) {
                // 创建集合
                qdrantClient.createCollectionAsync(collectionName,
                        VectorParams.newBuilder()
                                .setDistance(Distance.Cosine)
                                .setSize(vectorDimension)
                                .build()
                ).get();
                logger.info("QdrantDomainKnowledgeStore#initializeCollection 创建集合: {}", collectionName);
            } else {
                logger.info("QdrantDomainKnowledgeStore#initializeCollection 集合已存在: {}", collectionName);
            }
        } catch (Exception e) {
            logger.error("QdrantDomainKnowledgeStore#initializeCollection 初始化集合失败", e);
            throw new RuntimeException("Failed to initialize Qdrant collection", e);
        }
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
            // 生成embedding向量
            float[] embedding = generateEmbedding(semantics.getEmbeddingText());

            // 构建PointStruct
            PointStruct point = buildPoint(semantics, embedding);

            // 存入Qdrant向量数据库
            qdrantClient.upsertAsync(collectionName, List.of(point)).get();

            // 更新本地索引
            updateLocalIndex(semantics);

            logger.debug("QdrantDomainKnowledgeStore#store 存储组件语义到Qdrant: {}", semantics.getClassName());

        } catch (Exception e) {
            logger.error("QdrantDomainKnowledgeStore#store 存储组件语义失败: {}", semantics.getClassName(), e);
            throw new RuntimeException("Failed to store component semantics to Qdrant", e);
        }
    }

    @Override
    public void storeAll(List<DomainComponentSemantics> semanticsList) {
        if (semanticsList == null || semanticsList.isEmpty()) {
            return;
        }

        try {
            List<PointStruct> points = new ArrayList<>();

            for (DomainComponentSemantics semantics : semanticsList) {
                if (semantics.getEmbeddingText() == null) {
                    semantics.generateEmbeddingText();
                }
                float[] embedding = generateEmbedding(semantics.getEmbeddingText());
                points.add(buildPoint(semantics, embedding));
                updateLocalIndex(semantics);
            }

            // 批量存入Qdrant向量数据库
            qdrantClient.upsertAsync(collectionName, points).get();

            logger.info("QdrantDomainKnowledgeStore#storeAll 批量存储 {} 个组件语义到Qdrant", semanticsList.size());

        } catch (Exception e) {
            logger.error("QdrantDomainKnowledgeStore#storeAll 批量存储组件语义失败", e);
            throw new RuntimeException("Failed to store component semantics batch to Qdrant", e);
        }
    }

    @Override
    public List<DomainComponentMatch> searchByDescription(String businessDescription, int topK) {
        return searchByDescription(businessDescription, null, topK);
    }

    @Override
    public List<DomainComponentMatch> searchByDescription(String businessDescription, String projectId, int topK) {
        if (businessDescription == null || businessDescription.isBlank()) {
            return java.util.Collections.emptyList();
        }

        try {
            // 生成查询向量
            float[] queryEmbedding = generateEmbedding(businessDescription);

            // 构建搜索请求
            SearchPoints.Builder searchBuilder = SearchPoints.newBuilder()
                    .setCollectionName(collectionName)
                    .addAllVector(toFloatList(queryEmbedding))
                    .setLimit(topK)
                    .setScoreThreshold((float) similarityThreshold)
                    .setWithPayload(Points.WithPayloadSelector.newBuilder().setEnable(true).build());

            // 如果指定了项目ID，添加过滤条件
            if (projectId != null && !projectId.isBlank()) {
                searchBuilder.setFilter(Filter.newBuilder()
                        .addMust(matchKeyword(METADATA_PROJECT_ID, projectId))
                        .build());
            }

            List<ScoredPoint> results = qdrantClient.searchAsync(searchBuilder.build()).get();

            logger.debug("QdrantDomainKnowledgeStore#searchByDescription 查询='{}', 项目='{}', 结果数={}",
                    businessDescription.substring(0, Math.min(50, businessDescription.length())),
                    projectId, results.size());

            return results.stream()
                    .map(this::scoredPointToMatch)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toList());

        } catch (Exception e) {
            logger.error("QdrantDomainKnowledgeStore#searchByDescription 搜索失败: {}", businessDescription, e);
            return java.util.Collections.emptyList();
        }
    }

    @Override
    public List<DomainComponentMatch> searchByRequirement(String requirement, String projectId, int topK) {
        // 可以对需求进行预处理，提取关键领域概念
        String enhancedQuery = enhanceRequirementQuery(requirement);
        return searchByDescription(enhancedQuery, projectId, topK);
    }

    @Override
    public List<DomainComponentMatch> searchByTypeFilter(String query, String projectId,
                                                          List<DomainComponentType> types, int topK) {
        if (query == null || query.isBlank() || types == null || types.isEmpty()) {
            return java.util.Collections.emptyList();
        }

        try {
            // 生成查询向量
            float[] queryEmbedding = generateEmbedding(query);

            // 构建类型过滤条件
            List<String> typeNames = types.stream()
                    .map(Enum::name)
                    .collect(Collectors.toList());

            Filter filter = Filter.newBuilder()
                    .addMust(matchKeyword(METADATA_PROJECT_ID, projectId))
                    .addMust(matchKeywords(METADATA_COMPONENT_TYPE, typeNames))
                    .build();

            SearchPoints searchRequest = SearchPoints.newBuilder()
                    .setCollectionName(collectionName)
                    .addAllVector(toFloatList(queryEmbedding))
                    .setLimit(topK)
                    .setScoreThreshold((float) similarityThreshold)
                    .setWithPayload(Points.WithPayloadSelector.newBuilder().setEnable(true).build())
                    .setFilter(filter)
                    .build();

            List<ScoredPoint> results = qdrantClient.searchAsync(searchRequest).get();

            logger.debug("QdrantDomainKnowledgeStore#searchByTypeFilter 查询='{}', 类型={}, 结果数={}",
                    query, typeNames, results.size());

            return results.stream()
                    .map(this::scoredPointToMatch)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toList());

        } catch (Exception e) {
            logger.error("QdrantDomainKnowledgeStore#searchByTypeFilter 按类型过滤搜索失败", e);
            return java.util.Collections.emptyList();
        }
    }

    /**
     * 按领域（domain）过滤搜索
     */
    public List<DomainComponentMatch> searchByDomain(String query, String projectId, String domain, int topK) {
        if (query == null || query.isBlank()) {
            return java.util.Collections.emptyList();
        }

        try {
            float[] queryEmbedding = generateEmbedding(query);

            Filter.Builder filterBuilder = Filter.newBuilder()
                    .addMust(matchKeyword(METADATA_PROJECT_ID, projectId));

            if (domain != null && !domain.isBlank()) {
                filterBuilder.addMust(matchKeyword(METADATA_DOMAIN, domain));
            }

            SearchPoints searchRequest = SearchPoints.newBuilder()
                    .setCollectionName(collectionName)
                    .addAllVector(toFloatList(queryEmbedding))
                    .setLimit(topK)
                    .setScoreThreshold((float) similarityThreshold)
                    .setWithPayload(Points.WithPayloadSelector.newBuilder().setEnable(true).build())
                    .setFilter(filterBuilder.build())
                    .build();

            List<ScoredPoint> results = qdrantClient.searchAsync(searchRequest).get();

            return results.stream()
                    .map(this::scoredPointToMatch)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toList());

        } catch (Exception e) {
            logger.error("QdrantDomainKnowledgeStore#searchByDomain 按领域过滤搜索失败", e);
            return java.util.Collections.emptyList();
        }
    }

    /**
     * 按限界上下文过滤搜索
     */
    public List<DomainComponentMatch> searchByBoundedContext(String query, String projectId, 
                                                             String boundedContext, int topK) {
        if (query == null || query.isBlank()) {
            return java.util.Collections.emptyList();
        }

        try {
            float[] queryEmbedding = generateEmbedding(query);

            Filter.Builder filterBuilder = Filter.newBuilder()
                    .addMust(matchKeyword(METADATA_PROJECT_ID, projectId));

            if (boundedContext != null && !boundedContext.isBlank()) {
                filterBuilder.addMust(matchKeyword(METADATA_BOUNDED_CONTEXT, boundedContext));
            }

            SearchPoints searchRequest = SearchPoints.newBuilder()
                    .setCollectionName(collectionName)
                    .addAllVector(toFloatList(queryEmbedding))
                    .setLimit(topK)
                    .setScoreThreshold((float) similarityThreshold)
                    .setWithPayload(Points.WithPayloadSelector.newBuilder().setEnable(true).build())
                    .setFilter(filterBuilder.build())
                    .build();

            List<ScoredPoint> results = qdrantClient.searchAsync(searchRequest).get();

            return results.stream()
                    .map(this::scoredPointToMatch)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toList());

        } catch (Exception e) {
            logger.error("QdrantDomainKnowledgeStore#searchByBoundedContext 按上下文过滤搜索失败", e);
            return java.util.Collections.emptyList();
        }
    }

    @Override
    public Optional<DomainComponentSemantics> findByClassName(String className, String projectId) {
        String componentId = classNameIndex.get(projectId + ":" + className);
        if (componentId != null) {
            return findById(componentId);
        }

        // 如果本地索引没有，尝试从Qdrant搜索
        try {
            Filter filter = Filter.newBuilder()
                    .addMust(matchKeyword(METADATA_PROJECT_ID, projectId))
                    .addMust(matchKeyword(METADATA_CLASS_NAME, className))
                    .build();

            // 使用scroll来精确查找
            Points.ScrollPoints scrollRequest = Points.ScrollPoints.newBuilder()
                    .setCollectionName(collectionName)
                    .setFilter(filter)
                    .setLimit(1)
                    .setWithPayload(Points.WithPayloadSelector.newBuilder().setEnable(true).build())
                    .build();
            List<Points.RetrievedPoint> results = qdrantClient.scrollAsync(scrollRequest).get().getResultList();

            if (!results.isEmpty()) {
                DomainComponentSemantics semantics = retrievedPointToSemantics(results.get(0));
                if (semantics != null) {
                    // 更新本地索引
                    updateLocalIndex(semantics);
                }
                return Optional.ofNullable(semantics);
            }
        } catch (Exception e) {
            logger.warn("QdrantDomainKnowledgeStore#findByClassName 按类名查找失败: {}", className, e);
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
            // 使用点ID直接获取
            List<Points.RetrievedPoint> results = qdrantClient.retrieveAsync(
                    collectionName,
                    List.of(id(UUID.fromString(componentId))),
                    true,
                    false,
                    null
            ).get();

            if (!results.isEmpty()) {
                return Optional.ofNullable(retrievedPointToSemantics(results.get(0)));
            }
        } catch (Exception e) {
            logger.warn("QdrantDomainKnowledgeStore#findById 按ID查找失败: {}", componentId, e);
        }

        return Optional.empty();
    }

    @Override
    public List<DomainComponentSemantics> findAllByProject(String projectId) {
        if (projectId == null) {
            return java.util.Collections.emptyList();
        }

        try {
            Filter filter = Filter.newBuilder()
                    .addMust(matchKeyword(METADATA_PROJECT_ID, projectId))
                    .build();

            // 使用scroll获取所有点
            Points.ScrollPoints scrollRequest = Points.ScrollPoints.newBuilder()
                    .setCollectionName(collectionName)
                    .setFilter(filter)
                    .setLimit(1000) // 假设单个项目不超过1000个组件
                    .setWithPayload(Points.WithPayloadSelector.newBuilder().setEnable(true).build())
                    .build();
            List<Points.RetrievedPoint> results = qdrantClient.scrollAsync(scrollRequest).get().getResultList();

            logger.info("QdrantDomainKnowledgeStore#findAllByProject 获取项目 {} 的所有组件，数量={}", 
                    projectId, results.size());

            return results.stream()
                    .map(this::retrievedPointToSemantics)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toList());

        } catch (Exception e) {
            logger.error("QdrantDomainKnowledgeStore#findAllByProject 获取项目所有组件失败: {}", projectId, e);
            return java.util.Collections.emptyList();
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
            // 从Qdrant向量数据库删除
            qdrantClient.deleteAsync(
                    collectionName,
                    List.of(id(UUID.fromString(componentId)))
            ).get();

            logger.debug("QdrantDomainKnowledgeStore#delete 删除组件语义: {}", componentId);

        } catch (Exception e) {
            logger.error("QdrantDomainKnowledgeStore#delete 删除组件语义失败: {}", componentId, e);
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
                // 使用过滤器删除项目下的所有点
                Filter filter = Filter.newBuilder()
                        .addMust(matchKeyword(METADATA_PROJECT_ID, projectId))
                        .build();

                qdrantClient.deleteAsync(
                        collectionName,
                        filter
                ).get();

                // 清理本地索引
                classNameIndex.entrySet().removeIf(e -> e.getKey().startsWith(projectId + ":"));
                fqnIndex.entrySet().removeIf(e -> e.getKey().startsWith(projectId + ":"));
                sourceHashIndex.entrySet().removeIf(e -> e.getKey().startsWith(projectId + ":"));

                logger.info("QdrantDomainKnowledgeStore#deleteByProject 删除项目 {} 的所有组件语义，数量={}", 
                        projectId, componentIds.size());

            } catch (Exception e) {
                logger.error("QdrantDomainKnowledgeStore#deleteByProject 删除项目组件语义失败: {}", projectId, e);
            }
        }
    }

    @Override
    public void deleteByFilePath(String projectId, String filePath) {
        if (projectId == null || filePath == null) {
            return;
        }

        try {
            // 使用过滤器删除指定文件路径的组件
            Filter filter = Filter.newBuilder()
                    .addMust(matchKeyword(METADATA_PROJECT_ID, projectId))
                    .addMust(matchKeyword(METADATA_FILE_PATH, filePath))
                    .build();

            // 先查询出要删除的组件（用于更新本地索引）
            Points.ScrollPoints scrollRequest = Points.ScrollPoints.newBuilder()
                    .setCollectionName(collectionName)
                    .setFilter(filter)
                    .setLimit(10)
                    .setWithPayload(Points.WithPayloadSelector.newBuilder().setEnable(true).build())
                    .build();
            List<Points.RetrievedPoint> results = qdrantClient.scrollAsync(scrollRequest).get().getResultList();

            // 删除向量数据库中的点
            qdrantClient.deleteAsync(collectionName, filter).get();

            // 更新本地索引
            for (Points.RetrievedPoint point : results) {
                try {
                    String className = point.getPayloadMap().get(METADATA_CLASS_NAME).getStringValue();
                    String fqn = point.getPayloadMap().get(METADATA_FQN).getStringValue();
                    
                    classNameIndex.remove(projectId + ":" + className);
                    fqnIndex.remove(projectId + ":" + fqn);
                    sourceHashIndex.remove(projectId + ":" + className);
                } catch (Exception e) {
                    logger.warn("QdrantDomainKnowledgeStore#deleteByFilePath 更新本地索引失败", e);
                }
            }

            logger.info("QdrantDomainKnowledgeStore#deleteByFilePath 删除文件 {} 的组件语义，数量={}", 
                    filePath, results.size());

        } catch (Exception e) {
            logger.error("QdrantDomainKnowledgeStore#deleteByFilePath 删除文件组件语义失败: {} / {}", 
                    projectId, filePath, e);
        }
    }

    @Override
    public boolean needsUpdate(String className, String projectId, String sourceCodeHash) {
        String existingHash = sourceHashIndex.get(projectId + ":" + className);
        if (existingHash == null) {
            // 没有记录，需要索引
            return true;
        }
        // 哈希不同，需要更新
        return !Objects.equals(existingHash, sourceCodeHash);
    }

    @Override
    public StoreStatistics getStatistics() {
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
                // 简化实现
                return java.util.Collections.emptyMap();
            }
        };
    }

    // ============ 私有方法 ============

    /**
     * 生成embedding向量
     */
    private float[] generateEmbedding(String text) {
        if (embeddingModel == null) {
            throw new IllegalStateException("EmbeddingModel is required for generating embeddings");
        }
        return embeddingModel.embed(text);
    }

    /**
     * 将float数组转换为List<Float>
     */
    private List<Float> toFloatList(float[] array) {
        List<Float> list = new ArrayList<>(array.length);
        for (float f : array) {
            list.add(f);
        }
        return list;
    }

    private PointStruct buildPoint(DomainComponentSemantics semantics, float[] embedding) throws JsonProcessingException {
        // 使用componentId作为点的UUID
        String componentId = semantics.getComponentId();
        UUID pointId;
        try {
            pointId = UUID.fromString(componentId);
        } catch (IllegalArgumentException e) {
            // 如果不是有效的UUID，生成一个新的
            pointId = UUID.nameUUIDFromBytes(componentId.getBytes());
        }

        Map<String, io.qdrant.client.grpc.JsonWithInt.Value> payload = new HashMap<>();
        payload.put(METADATA_COMPONENT_ID, value(semantics.getComponentId()));
        payload.put(METADATA_CLASS_NAME, value(semantics.getClassName() != null ? semantics.getClassName() : ""));
        payload.put(METADATA_FQN, value(semantics.getFullyQualifiedName() != null ? semantics.getFullyQualifiedName() : ""));
        payload.put(METADATA_PACKAGE_NAME, value(semantics.getPackageName() != null ? semantics.getPackageName() : ""));
        payload.put(METADATA_PROJECT_ID, value(semantics.getProjectId() != null ? semantics.getProjectId() : ""));
        payload.put(METADATA_COMPONENT_TYPE, value(semantics.getType() != null ? semantics.getType().name() : "UNKNOWN"));
        payload.put(METADATA_DOMAIN, value(semantics.getDomainContext() != null ? semantics.getDomainContext() : ""));
        payload.put(METADATA_BOUNDED_CONTEXT, value(semantics.getDomainContext() != null ? semantics.getDomainContext() : ""));
        payload.put(METADATA_SOURCE_HASH, value(semantics.getSourceCodeHash() != null ? semantics.getSourceCodeHash() : ""));
        payload.put(METADATA_FILE_PATH, value(semantics.getFilePath() != null ? semantics.getFilePath() : ""));
        payload.put(METADATA_ANALYSIS_SOURCE, value(semantics.getAnalyzedBy() != null ? semantics.getAnalyzedBy() : ""));
        payload.put(METADATA_SEMANTICS_JSON, value(objectMapper.writeValueAsString(semantics)));
        payload.put(METADATA_EMBEDDING_TEXT, value(semantics.getEmbeddingText() != null ? semantics.getEmbeddingText() : ""));

        return PointStruct.newBuilder()
                .setId(id(pointId))
                .setVectors(vectors(toFloatList(embedding)))
                .putAllPayload(payload)
                .build();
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

            if (semantics.getSourceCodeHash() != null && semantics.getClassName() != null) {
                sourceHashIndex.put(projectId + ":" + semantics.getClassName(), semantics.getSourceCodeHash());
            }
        }
    }

    private DomainComponentMatch scoredPointToMatch(ScoredPoint scoredPoint) {
        try {
            DomainComponentSemantics semantics = payloadToSemantics(scoredPoint.getPayloadMap());
            if (semantics == null) {
                return null;
            }

            double score = scoredPoint.getScore();
            return new DomainComponentMatch(semantics, score, "Qdrant向量相似度匹配");

        } catch (Exception e) {
            logger.warn("QdrantDomainKnowledgeStore#scoredPointToMatch 转换ScoredPoint到Match失败", e);
            return null;
        }
    }

    private DomainComponentSemantics retrievedPointToSemantics(Points.RetrievedPoint point) {
        try {
            return payloadToSemantics(point.getPayloadMap());
        } catch (Exception e) {
            logger.warn("QdrantDomainKnowledgeStore#retrievedPointToSemantics 转换RetrievedPoint到Semantics失败", e);
            return null;
        }
    }

    private DomainComponentSemantics payloadToSemantics(Map<String, io.qdrant.client.grpc.JsonWithInt.Value> payload) {
        try {
            String json = payload.get(METADATA_SEMANTICS_JSON).getStringValue();
            if (json != null && !json.isEmpty()) {
                return objectMapper.readValue(json, DomainComponentSemantics.class);
            }

            // 如果没有完整JSON，从payload重建基本信息
            return DomainComponentSemantics.builder()
                    .componentId(payload.get(METADATA_COMPONENT_ID).getStringValue())
                    .className(payload.get(METADATA_CLASS_NAME).getStringValue())
                    .fullyQualifiedName(payload.get(METADATA_FQN).getStringValue())
                    .packageName(payload.get(METADATA_PACKAGE_NAME).getStringValue())
                    .projectId(payload.get(METADATA_PROJECT_ID).getStringValue())
                    .domainContext(payload.get(METADATA_DOMAIN).getStringValue())
                    .sourceCodeHash(payload.get(METADATA_SOURCE_HASH).getStringValue())
                    .embeddingText(payload.get(METADATA_EMBEDDING_TEXT).getStringValue())
                    .build();

        } catch (Exception e) {
            logger.warn("QdrantDomainKnowledgeStore#payloadToSemantics 转换Payload到Semantics失败", e);
            return null;
        }
    }

    private String enhanceRequirementQuery(String requirement) {
        // 可以在这里添加需求预处理逻辑
        // 例如：提取关键领域概念、移除无关词汇等
        return requirement;
    }

    /**
     * 清空本地索引（用于测试或重建索引）
     */
    public void clearLocalIndex() {
        classNameIndex.clear();
        fqnIndex.clear();
        projectIndex.clear();
        sourceHashIndex.clear();
        logger.info("QdrantDomainKnowledgeStore#clearLocalIndex 清空本地索引");
    }

    /**
     * 获取项目中已索引的类名列表
     */
    public Set<String> getIndexedClassNames(String projectId) {
        return classNameIndex.keySet().stream()
                .filter(key -> key.startsWith(projectId + ":"))
                .map(key -> key.substring(projectId.length() + 1))
                .collect(Collectors.toSet());
    }

    /**
     * 获取源码哈希（用于增量索引检测）
     */
    public String getSourceHash(String projectId, String className) {
        return sourceHashIndex.get(projectId + ":" + className);
    }

    /**
     * 关闭客户端连接
     */
    public void close() {
        try {
            qdrantClient.close();
            logger.info("QdrantDomainKnowledgeStore#close 关闭Qdrant客户端连接");
        } catch (Exception e) {
            logger.warn("QdrantDomainKnowledgeStore#close 关闭Qdrant客户端连接失败", e);
        }
    }
}

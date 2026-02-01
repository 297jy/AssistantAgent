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
package com.alibaba.assistant.agent.extension.ddd.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * DDD扩展模块配置属性。
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
@ConfigurationProperties(prefix = "spring.ai.alibaba.codeact.extension.ddd")
public class DDDExtensionProperties {

    /**
     * 是否启用DDD扩展模块
     */
    private boolean enabled = true;

    /**
     * 是否启用阶段隔离（必须用户确认才能进入下一阶段）
     */
    private boolean phaseIsolationEnabled = true;

    /**
     * 是否启用设计透明化（要求解释所有设计决策）
     */
    private boolean designTransparencyEnabled = true;

    /**
     * 阶段一配置
     */
    private PhaseOneConfig phaseOne = new PhaseOneConfig();

    /**
     * 阶段二配置
     */
    private PhaseTwoConfig phaseTwo = new PhaseTwoConfig();

    /**
     * 阶段三配置
     */
    private PhaseThreeConfig phaseThree = new PhaseThreeConfig();

    /**
     * 日志配置
     */
    private LoggingConfig logging = new LoggingConfig();

    /**
     * 项目扫描配置
     */
    private ProjectScanningConfig projectScanning = new ProjectScanningConfig();

    /**
     * 语义分析配置
     */
    private SemanticAnalysisConfig semanticAnalysis = new SemanticAnalysisConfig();

    /**
     * 向量存储配置
     */
    private VectorStoreConfig vectorStore = new VectorStoreConfig();

    /**
     * LLM代码扫描器配置
     */
    private LLMScannerConfig llmScanner = new LLMScannerConfig();

    // ============ Inner Classes ============

    /**
     * 阶段一配置
     */
    public static class PhaseOneConfig {
        /**
         * 是否自动推断子域类型
         */
        private boolean autoInferSubDomainType = true;
        
        /**
         * 是否强制要求聚合划分理由
         */
        private boolean requireAggregateJustification = true;

        public boolean isAutoInferSubDomainType() {
            return autoInferSubDomainType;
        }

        public void setAutoInferSubDomainType(boolean autoInferSubDomainType) {
            this.autoInferSubDomainType = autoInferSubDomainType;
        }

        public boolean isRequireAggregateJustification() {
            return requireAggregateJustification;
        }

        public void setRequireAggregateJustification(boolean requireAggregateJustification) {
            this.requireAggregateJustification = requireAggregateJustification;
        }
    }

    /**
     * 阶段二配置
     */
    public static class PhaseTwoConfig {
        /**
         * 是否启用状态机验证
         */
        private boolean stateMachineValidationEnabled = true;
        
        /**
         * 是否强制要求设计理由
         */
        private boolean requireDesignRationale = true;

        public boolean isStateMachineValidationEnabled() {
            return stateMachineValidationEnabled;
        }

        public void setStateMachineValidationEnabled(boolean stateMachineValidationEnabled) {
            this.stateMachineValidationEnabled = stateMachineValidationEnabled;
        }

        public boolean isRequireDesignRationale() {
            return requireDesignRationale;
        }

        public void setRequireDesignRationale(boolean requireDesignRationale) {
            this.requireDesignRationale = requireDesignRationale;
        }
    }

    /**
     * 阶段三配置
     */
    public static class PhaseThreeConfig {
        /**
         * 是否必须提供现有代码
         */
        private boolean requireExistingCode = true;
        
        /**
         * 是否生成仓库接口
         */
        private boolean generateRepository = true;
        
        /**
         * 是否生成领域事件
         */
        private boolean generateDomainEvents = true;
        
        /**
         * 默认使用Lombok
         */
        private boolean useLombok = true;
        
        /**
         * 默认使用JPA注解
         */
        private boolean useJpa = true;

        public boolean isRequireExistingCode() {
            return requireExistingCode;
        }

        public void setRequireExistingCode(boolean requireExistingCode) {
            this.requireExistingCode = requireExistingCode;
        }

        public boolean isGenerateRepository() {
            return generateRepository;
        }

        public void setGenerateRepository(boolean generateRepository) {
            this.generateRepository = generateRepository;
        }

        public boolean isGenerateDomainEvents() {
            return generateDomainEvents;
        }

        public void setGenerateDomainEvents(boolean generateDomainEvents) {
            this.generateDomainEvents = generateDomainEvents;
        }

        public boolean isUseLombok() {
            return useLombok;
        }

        public void setUseLombok(boolean useLombok) {
            this.useLombok = useLombok;
        }

        public boolean isUseJpa() {
            return useJpa;
        }

        public void setUseJpa(boolean useJpa) {
            this.useJpa = useJpa;
        }
    }

    /**
     * 日志配置
     */
    public static class LoggingConfig {
        /**
         * 是否启用详细日志
         */
        private boolean enabled = true;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }
    }

    /**
     * 项目扫描配置
     */
    public static class ProjectScanningConfig {
        /**
         * 是否启用项目扫描功能
         */
        private boolean enabled = true;

        /**
         * 启动时是否自动扫描
         */
        private boolean autoScanOnStartup = false;

        /**
         * 是否监听代码变更
         */
        private boolean watchForChanges = false;

        /**
         * 扫描注解
         */
        private boolean scanAnnotations = true;

        /**
         * 扫描命名约定
         */
        private boolean scanNamingConvention = true;

        /**
         * 扫描包结构
         */
        private boolean scanPackageStructure = true;

        /**
         * 扫描继承关系
         */
        private boolean scanInheritance = true;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public boolean isAutoScanOnStartup() {
            return autoScanOnStartup;
        }

        public void setAutoScanOnStartup(boolean autoScanOnStartup) {
            this.autoScanOnStartup = autoScanOnStartup;
        }

        public boolean isWatchForChanges() {
            return watchForChanges;
        }

        public void setWatchForChanges(boolean watchForChanges) {
            this.watchForChanges = watchForChanges;
        }

        public boolean isScanAnnotations() {
            return scanAnnotations;
        }

        public void setScanAnnotations(boolean scanAnnotations) {
            this.scanAnnotations = scanAnnotations;
        }

        public boolean isScanNamingConvention() {
            return scanNamingConvention;
        }

        public void setScanNamingConvention(boolean scanNamingConvention) {
            this.scanNamingConvention = scanNamingConvention;
        }

        public boolean isScanPackageStructure() {
            return scanPackageStructure;
        }

        public void setScanPackageStructure(boolean scanPackageStructure) {
            this.scanPackageStructure = scanPackageStructure;
        }

        public boolean isScanInheritance() {
            return scanInheritance;
        }

        public void setScanInheritance(boolean scanInheritance) {
            this.scanInheritance = scanInheritance;
        }
    }

    /**
     * 语义分析配置
     */
    public static class SemanticAnalysisConfig {
        /**
         * 是否启用语义分析
         */
        private boolean enabled = true;

        /**
         * 批量分析大小
         */
        private int batchSize = 10;

        /**
         * 并发请求数
         */
        private int concurrentRequests = 3;

        /**
         * 是否缓存分析结果
         */
        private boolean cacheResults = true;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public int getBatchSize() {
            return batchSize;
        }

        public void setBatchSize(int batchSize) {
            this.batchSize = batchSize;
        }

        public int getConcurrentRequests() {
            return concurrentRequests;
        }

        public void setConcurrentRequests(int concurrentRequests) {
            this.concurrentRequests = concurrentRequests;
        }

        public boolean isCacheResults() {
            return cacheResults;
        }

        public void setCacheResults(boolean cacheResults) {
            this.cacheResults = cacheResults;
        }
    }

    /**
     * 向量存储配置
     */
    public static class VectorStoreConfig {
        /**
         * 是否启用向量存储
         */
        private boolean enabled = true;

        /**
         * 存储类型: memory, vectorstore, qdrant
         */
        private String type = "memory";

        /**
         * 集合名称
         */
        private String collectionName = "ddd_domain_components";

        /**
         * Embedding模型
         */
        private String embeddingModel = "text-embedding-v3";

        /**
         * 相似度阈值
         */
        private double similarityThreshold = 0.7;

        /**
         * Qdrant服务地址
         */
        private String qdrantHost = "localhost";

        /**
         * Qdrant GRPC端口
         */
        private int qdrantPort = 6334;

        /**
         * Qdrant集合名称（用于LLM分析结果存储）
         */
        private String qdrantCollectionName = "ddd_domain_analysis";

        /**
         * Qdrant API Key（可选）
         */
        private String qdrantApiKey;

        /**
         * 向量维度（根据embedding模型设置）
         */
        private int vectorDimension = 1536;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getType() {
            return type;
        }

        public void setType(String type) {
            this.type = type;
        }

        public String getCollectionName() {
            return collectionName;
        }

        public void setCollectionName(String collectionName) {
            this.collectionName = collectionName;
        }

        public String getEmbeddingModel() {
            return embeddingModel;
        }

        public void setEmbeddingModel(String embeddingModel) {
            this.embeddingModel = embeddingModel;
        }

        public double getSimilarityThreshold() {
            return similarityThreshold;
        }

        public void setSimilarityThreshold(double similarityThreshold) {
            this.similarityThreshold = similarityThreshold;
        }

        public String getQdrantHost() {
            return qdrantHost;
        }

        public void setQdrantHost(String qdrantHost) {
            this.qdrantHost = qdrantHost;
        }

        public int getQdrantPort() {
            return qdrantPort;
        }

        public void setQdrantPort(int qdrantPort) {
            this.qdrantPort = qdrantPort;
        }

        public String getQdrantCollectionName() {
            return qdrantCollectionName;
        }

        public void setQdrantCollectionName(String qdrantCollectionName) {
            this.qdrantCollectionName = qdrantCollectionName;
        }

        public String getQdrantApiKey() {
            return qdrantApiKey;
        }

        public void setQdrantApiKey(String qdrantApiKey) {
            this.qdrantApiKey = qdrantApiKey;
        }

        public int getVectorDimension() {
            return vectorDimension;
        }

        public void setVectorDimension(int vectorDimension) {
            this.vectorDimension = vectorDimension;
        }
    }

    /**
     * LLM代码扫描器配置（用于阶段一领域建模）
     */
    public static class LLMScannerConfig {
        /**
         * 是否启用LLM代码扫描器
         */
        private boolean enabled = true;

        /**
         * 默认分析深度: quick, standard, deep
         */
        private String defaultAnalysisDepth = "standard";

        /**
         * 并发分析线程数
         */
        private int concurrentThreads = 3;

        /**
         * 单个类代码最大长度（超过会截断）
         */
        private int maxCodeLength = 8000;

        /**
         * 是否启用分析结果缓存
         */
        private boolean cacheEnabled = true;

        /**
         * LLM调用超时时间（秒）
         */
        private int llmTimeoutSeconds = 120;

        /**
         * 是否在启动时自动索引项目代码
         */
        private boolean autoIndexOnStartup = false;

        /**
         * 自动索引的项目路径
         */
        private String indexProjectPath;

        /**
         * 自动索引的项目ID
         */
        private String indexProjectId;

        /**
         * 需要包含的包路径模式（逗号分隔）
         */
        private String includePackages;

        /**
         * 需要排除的包路径模式（逗号分隔）
         */
        private String excludePackages;

        /**
         * 是否启用增量索引（只分析变更的文件）
         */
        private boolean incrementalIndex = true;

        /**
         * 是否启用文件监听（自动监听项目目录变更并重新分析）
         */
        private boolean autoWatch = false;

        /**
         * 文件变更检测间隔（秒）- 批量处理变更文件的时间间隔
         */
        private int watchIntervalSeconds = 30;

        /**
         * 索引时的默认topK返回数量
         */
        private int defaultTopK = 20;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getDefaultAnalysisDepth() {
            return defaultAnalysisDepth;
        }

        public void setDefaultAnalysisDepth(String defaultAnalysisDepth) {
            this.defaultAnalysisDepth = defaultAnalysisDepth;
        }

        public int getConcurrentThreads() {
            return concurrentThreads;
        }

        public void setConcurrentThreads(int concurrentThreads) {
            this.concurrentThreads = concurrentThreads;
        }

        public int getMaxCodeLength() {
            return maxCodeLength;
        }

        public void setMaxCodeLength(int maxCodeLength) {
            this.maxCodeLength = maxCodeLength;
        }

        public boolean isCacheEnabled() {
            return cacheEnabled;
        }

        public void setCacheEnabled(boolean cacheEnabled) {
            this.cacheEnabled = cacheEnabled;
        }

        public int getLlmTimeoutSeconds() {
            return llmTimeoutSeconds;
        }

        public void setLlmTimeoutSeconds(int llmTimeoutSeconds) {
            this.llmTimeoutSeconds = llmTimeoutSeconds;
        }

        public boolean isAutoIndexOnStartup() {
            return autoIndexOnStartup;
        }

        public void setAutoIndexOnStartup(boolean autoIndexOnStartup) {
            this.autoIndexOnStartup = autoIndexOnStartup;
        }

        public String getIndexProjectPath() {
            return indexProjectPath;
        }

        public void setIndexProjectPath(String indexProjectPath) {
            this.indexProjectPath = indexProjectPath;
        }

        public String getIndexProjectId() {
            return indexProjectId;
        }

        public void setIndexProjectId(String indexProjectId) {
            this.indexProjectId = indexProjectId;
        }

        public String getIncludePackages() {
            return includePackages;
        }

        public void setIncludePackages(String includePackages) {
            this.includePackages = includePackages;
        }

        public String getExcludePackages() {
            return excludePackages;
        }

        public void setExcludePackages(String excludePackages) {
            this.excludePackages = excludePackages;
        }

        public boolean isIncrementalIndex() {
            return incrementalIndex;
        }

        public void setIncrementalIndex(boolean incrementalIndex) {
            this.incrementalIndex = incrementalIndex;
        }

        public boolean isAutoWatch() {
            return autoWatch;
        }

        public void setAutoWatch(boolean autoWatch) {
            this.autoWatch = autoWatch;
        }

        public int getWatchIntervalSeconds() {
            return watchIntervalSeconds;
        }

        public void setWatchIntervalSeconds(int watchIntervalSeconds) {
            this.watchIntervalSeconds = watchIntervalSeconds;
        }

        public int getDefaultTopK() {
            return defaultTopK;
        }

        public void setDefaultTopK(int defaultTopK) {
            this.defaultTopK = defaultTopK;
        }
    }

    // ============ Getters and Setters ============

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isPhaseIsolationEnabled() {
        return phaseIsolationEnabled;
    }

    public void setPhaseIsolationEnabled(boolean phaseIsolationEnabled) {
        this.phaseIsolationEnabled = phaseIsolationEnabled;
    }

    public boolean isDesignTransparencyEnabled() {
        return designTransparencyEnabled;
    }

    public void setDesignTransparencyEnabled(boolean designTransparencyEnabled) {
        this.designTransparencyEnabled = designTransparencyEnabled;
    }

    public PhaseOneConfig getPhaseOne() {
        return phaseOne;
    }

    public void setPhaseOne(PhaseOneConfig phaseOne) {
        this.phaseOne = phaseOne;
    }

    public PhaseTwoConfig getPhaseTwo() {
        return phaseTwo;
    }

    public void setPhaseTwo(PhaseTwoConfig phaseTwo) {
        this.phaseTwo = phaseTwo;
    }

    public PhaseThreeConfig getPhaseThree() {
        return phaseThree;
    }

    public void setPhaseThree(PhaseThreeConfig phaseThree) {
        this.phaseThree = phaseThree;
    }

    public LoggingConfig getLogging() {
        return logging;
    }

    public void setLogging(LoggingConfig logging) {
        this.logging = logging;
    }

    public ProjectScanningConfig getProjectScanning() {
        return projectScanning;
    }

    public void setProjectScanning(ProjectScanningConfig projectScanning) {
        this.projectScanning = projectScanning;
    }

    public SemanticAnalysisConfig getSemanticAnalysis() {
        return semanticAnalysis;
    }

    public void setSemanticAnalysis(SemanticAnalysisConfig semanticAnalysis) {
        this.semanticAnalysis = semanticAnalysis;
    }

    public VectorStoreConfig getVectorStore() {
        return vectorStore;
    }

    public void setVectorStore(VectorStoreConfig vectorStore) {
        this.vectorStore = vectorStore;
    }

    public LLMScannerConfig getLlmScanner() {
        return llmScanner;
    }

    public void setLlmScanner(LLMScannerConfig llmScanner) {
        this.llmScanner = llmScanner;
    }
}

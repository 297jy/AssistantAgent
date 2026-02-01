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
         * 存储类型: memory, analyticdb, milvus, pinecone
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
}

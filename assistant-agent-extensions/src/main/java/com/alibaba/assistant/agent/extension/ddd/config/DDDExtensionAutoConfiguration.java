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

import com.alibaba.assistant.agent.extension.ddd.DDDPhaseStateManager;
import com.alibaba.assistant.agent.extension.ddd.analyzer.DefaultDomainSemanticAnalyzer;
import com.alibaba.assistant.agent.extension.ddd.analyzer.DomainSemanticAnalyzer;
import com.alibaba.assistant.agent.extension.ddd.hook.DDDPhaseControlHook;
import com.alibaba.assistant.agent.extension.ddd.scanner.DefaultProjectDomainScanner;
import com.alibaba.assistant.agent.extension.ddd.scanner.ProjectDomainScanner;
import com.alibaba.assistant.agent.extension.ddd.service.DomainIndexingService;
import com.alibaba.assistant.agent.extension.ddd.store.DomainKnowledgeStore;
import com.alibaba.assistant.agent.extension.ddd.store.InMemoryDomainKnowledgeStore;
import com.alibaba.assistant.agent.extension.ddd.store.QdrantDomainKnowledgeStore;
import com.alibaba.assistant.agent.extension.ddd.tools.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import java.util.ArrayList;
import java.util.List;

/**
 * DDD扩展模块自动配置。
 *
 * <p>当配置 spring.ai.alibaba.codeact.extension.ddd.enabled=true 时启用。
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
@Configuration
@ConditionalOnProperty(prefix = "spring.ai.alibaba.codeact.extension.ddd", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(DDDExtensionProperties.class)
public class DDDExtensionAutoConfiguration {

    private static final Logger logger = LoggerFactory.getLogger(DDDExtensionAutoConfiguration.class);

    /**
     * 创建DDD阶段状态管理器Bean
     */
    @Bean
    public DDDPhaseStateManager dddPhaseStateManager() {
        logger.info("DDDExtensionAutoConfiguration#dddPhaseStateManager 创建DDD阶段状态管理器");
        return new DDDPhaseStateManager();
    }

    /**
     * 创建DDD阶段控制Hook
     */
    @Bean
    public DDDPhaseControlHook dddPhaseControlHook(
            DDDPhaseStateManager stateManager,
            DDDExtensionProperties properties) {
        logger.info("DDDExtensionAutoConfiguration#dddPhaseControlHook 创建DDD阶段控制Hook");
        return new DDDPhaseControlHook(stateManager, properties);
    }

    // ============ 项目扫描与语义分析组件 ============

    /**
     * 项目领域扫描器
     */
    @Bean
    @ConditionalOnProperty(prefix = "spring.ai.alibaba.codeact.extension.ddd.project-scanning", 
                          name = "enabled", havingValue = "true", matchIfMissing = true)
    public ProjectDomainScanner projectDomainScanner() {
        logger.info("DDDExtensionAutoConfiguration#projectDomainScanner 创建项目领域扫描器");
        return new DefaultProjectDomainScanner();
    }

    /**
     * 领域语义分析器
     */
    @Bean
    @ConditionalOnBean(ChatModel.class)
    @ConditionalOnProperty(prefix = "spring.ai.alibaba.codeact.extension.ddd.semantic-analysis", 
                          name = "enabled", havingValue = "true", matchIfMissing = true)
    public DomainSemanticAnalyzer domainSemanticAnalyzer(
            ChatModel chatModel,
            DDDExtensionProperties properties) {
        logger.info("DDDExtensionAutoConfiguration#domainSemanticAnalyzer 创建领域语义分析器");
        
        DefaultDomainSemanticAnalyzer.DefaultAnalyzerConfig config = new DefaultDomainSemanticAnalyzer.DefaultAnalyzerConfig();
        config.setBatchSize(properties.getSemanticAnalysis().getBatchSize());
        config.setConcurrentRequests(properties.getSemanticAnalysis().getConcurrentRequests());
        config.setCacheEnabled(properties.getSemanticAnalysis().isCacheResults());
        
        return new DefaultDomainSemanticAnalyzer(chatModel, config);
    }

    /**
     * 领域知识存储 - 基于内存（默认）
     */
    @Bean
    @ConditionalOnMissingBean(DomainKnowledgeStore.class)
    @ConditionalOnProperty(prefix = "spring.ai.alibaba.codeact.extension.ddd.vector-store", 
                          name = "type", havingValue = "memory", matchIfMissing = true)
    public DomainKnowledgeStore inMemoryDomainKnowledgeStore(
            @Autowired(required = false) EmbeddingModel embeddingModel) {
        logger.info("DDDExtensionAutoConfiguration#inMemoryDomainKnowledgeStore 创建内存领域知识存储");
        return new InMemoryDomainKnowledgeStore(embeddingModel);
    }

    /**
     * 领域知识存储 - 基于Qdrant向量数据库（使用原生Qdrant客户端）
     * 当配置 vector-store.type=qdrant 且存在EmbeddingModel时启用
     */
    @Bean
    @Primary
    @ConditionalOnBean(EmbeddingModel.class)
    @ConditionalOnProperty(prefix = "spring.ai.alibaba.codeact.extension.ddd.vector-store", 
                          name = "type", havingValue = "qdrant")
    public QdrantDomainKnowledgeStore qdrantDomainKnowledgeStore(
            EmbeddingModel embeddingModel,
            DDDExtensionProperties properties) {
        logger.info("DDDExtensionAutoConfiguration#qdrantDomainKnowledgeStore 创建Qdrant领域知识存储（原生客户端）");
        
        DDDExtensionProperties.VectorStoreConfig config = properties.getVectorStore();
        String host = config.getQdrantHost();
        int port = config.getQdrantPort();
        String collectionName = config.getQdrantCollectionName();
        String apiKey = config.getQdrantApiKey();
        int vectorDimension = config.getVectorDimension();
        double similarityThreshold = config.getSimilarityThreshold();
        
        if (apiKey != null && !apiKey.isBlank()) {
            return new QdrantDomainKnowledgeStore(host, port, apiKey, collectionName, 
                    embeddingModel, vectorDimension, similarityThreshold);
        } else {
            return new QdrantDomainKnowledgeStore(host, port, collectionName, 
                    embeddingModel, vectorDimension, similarityThreshold);
        }
    }

    // ============ 领域索引服务 ============

    /**
     * 领域索引服务 - 应用启动时自动扫描并索引项目代码
     * 当配置 llm-scanner.auto-index-on-startup=true 时启用
     */
    @Bean
    @ConditionalOnBean({ProjectDomainScanner.class, ChatModel.class, QdrantDomainKnowledgeStore.class})
    @ConditionalOnProperty(prefix = "spring.ai.alibaba.codeact.extension.ddd.llm-scanner",
                          name = "auto-index-on-startup", havingValue = "true")
    public DomainIndexingService domainIndexingService(
            ProjectDomainScanner scanner,
            ChatModel chatModel,
            QdrantDomainKnowledgeStore knowledgeStore,
            DDDExtensionProperties properties) {
        logger.info("DDDExtensionAutoConfiguration#domainIndexingService 创建领域索引服务（启动时自动索引）");
        return new DomainIndexingService(scanner, chatModel, knowledgeStore, properties);
    }

    // ============ 阶段一工具 ============

    /**
     * 需求拆解器
     */
    @Bean
    public RequirementAnalyzerTool requirementAnalyzerTool() {
        logger.info("DDDExtensionAutoConfiguration#requirementAnalyzerTool 创建需求拆解器");
        return new RequirementAnalyzerTool();
    }

    /**
     * 上下文边界分析器
     */
    @Bean
    public ContextBoundaryAnalyzerTool contextBoundaryAnalyzerTool() {
        logger.info("DDDExtensionAutoConfiguration#contextBoundaryAnalyzerTool 创建上下文边界分析器");
        return new ContextBoundaryAnalyzerTool();
    }

    /**
     * 领域模型生成器
     */
    @Bean
    public DomainModelGeneratorTool domainModelGeneratorTool() {
        logger.info("DDDExtensionAutoConfiguration#domainModelGeneratorTool 创建领域模型生成器");
        return new DomainModelGeneratorTool();
    }

    // ============ 阶段二工具 ============

    /**
     * 业务流程梳理器
     */
    @Bean
    public BusinessFlowAnalyzerTool businessFlowAnalyzerTool() {
        logger.info("DDDExtensionAutoConfiguration#businessFlowAnalyzerTool 创建业务流程梳理器");
        return new BusinessFlowAnalyzerTool();
    }

    /**
     * 状态机验证器
     */
    @Bean
    public StateMachineValidatorTool stateMachineValidatorTool() {
        logger.info("DDDExtensionAutoConfiguration#stateMachineValidatorTool 创建状态机验证器");
        return new StateMachineValidatorTool();
    }

    // ============ 阶段三工具 ============

    /**
     * 代码库扫描器
     */
    @Bean
    public CodebaseScannerTool codebaseScannerTool() {
        logger.info("DDDExtensionAutoConfiguration#codebaseScannerTool 创建代码库扫描器");
        return new CodebaseScannerTool();
    }

    /**
     * 领域知识检索工具（用于阶段一领域建模）
     * 专注于从Qdrant向量数据库检索预索引的领域分析结果。
     * 项目代码扫描和索引由 DomainIndexingService 在应用启动时自动完成。
     */
    @Bean
    @ConditionalOnBean(DomainKnowledgeStore.class)
    @ConditionalOnProperty(prefix = "spring.ai.alibaba.codeact.extension.ddd.llm-scanner", 
                          name = "enabled", havingValue = "true", matchIfMissing = true)
    public LLMCodebaseScannerTool llmCodebaseScannerTool(DomainKnowledgeStore knowledgeStore) {
        logger.info("DDDExtensionAutoConfiguration#llmCodebaseScannerTool 创建领域知识检索器");
        return new LLMCodebaseScannerTool(knowledgeStore);
    }

    /**
     * DDD代码生成器
     */
    @Bean
    public DDDCodeGeneratorTool dddCodeGeneratorTool() {
        logger.info("DDDExtensionAutoConfiguration#dddCodeGeneratorTool 创建DDD代码生成器");
        return new DDDCodeGeneratorTool();
    }

    // ============ 新增工具 ============

    /**
     * 项目领域扫描工具
     */
    @Bean
    @ConditionalOnBean({ProjectDomainScanner.class, DomainKnowledgeStore.class})
    public ProjectDomainScanTool projectDomainScanTool(
            ProjectDomainScanner scanner,
            @Autowired(required = false) DomainSemanticAnalyzer analyzer,
            DomainKnowledgeStore store) {
        logger.info("DDDExtensionAutoConfiguration#projectDomainScanTool 创建项目领域扫描工具");
        return new ProjectDomainScanTool(scanner, analyzer, store);
    }

    /**
     * 领域知识搜索工具
     */
    @Bean
    @ConditionalOnBean(DomainKnowledgeStore.class)
    public DomainKnowledgeSearchTool domainKnowledgeSearchTool(DomainKnowledgeStore store) {
        logger.info("DDDExtensionAutoConfiguration#domainKnowledgeSearchTool 创建领域知识搜索工具");
        return new DomainKnowledgeSearchTool(store);
    }

    /**
     * 增强版需求分析工具
     */
    @Bean
    @ConditionalOnBean(DomainKnowledgeStore.class)
    public EnhancedRequirementAnalyzerTool enhancedRequirementAnalyzerTool(DomainKnowledgeStore store) {
        logger.info("DDDExtensionAutoConfiguration#enhancedRequirementAnalyzerTool 创建增强版需求分析工具");
        return new EnhancedRequirementAnalyzerTool(store);
    }

    /**
     * 增量代码生成工具
     */
    @Bean
    @ConditionalOnBean(DomainKnowledgeStore.class)
    public IncrementalCodeGeneratorTool incrementalCodeGeneratorTool(DomainKnowledgeStore store) {
        logger.info("DDDExtensionAutoConfiguration#incrementalCodeGeneratorTool 创建增量代码生成工具");
        return new IncrementalCodeGeneratorTool(store);
    }

    /**
     * 创建所有DDD工具列表（用于注入到Agent）
     */
    @Bean
    public List<DDDCodeactTool> dddCodeactTools(
            RequirementAnalyzerTool requirementAnalyzerTool,
            ContextBoundaryAnalyzerTool contextBoundaryAnalyzerTool,
            DomainModelGeneratorTool domainModelGeneratorTool,
            BusinessFlowAnalyzerTool businessFlowAnalyzerTool,
            StateMachineValidatorTool stateMachineValidatorTool,
            CodebaseScannerTool codebaseScannerTool,
            DDDCodeGeneratorTool dddCodeGeneratorTool,
            @Autowired(required = false) ProjectDomainScanTool projectDomainScanTool,
            @Autowired(required = false) DomainKnowledgeSearchTool domainKnowledgeSearchTool,
            @Autowired(required = false) EnhancedRequirementAnalyzerTool enhancedRequirementAnalyzerTool,
            @Autowired(required = false) IncrementalCodeGeneratorTool incrementalCodeGeneratorTool,
            @Autowired(required = false) LLMCodebaseScannerTool llmCodebaseScannerTool) {
        
        logger.info("DDDExtensionAutoConfiguration#dddCodeactTools 注册所有DDD工具");
        
        List<DDDCodeactTool> tools = new ArrayList<>();
        
        // 基础工具
        tools.add(requirementAnalyzerTool);
        tools.add(contextBoundaryAnalyzerTool);
        tools.add(domainModelGeneratorTool);
        tools.add(businessFlowAnalyzerTool);
        tools.add(stateMachineValidatorTool);
        tools.add(codebaseScannerTool);
        tools.add(dddCodeGeneratorTool);
        
        // 新增工具（如果可用）
        if (projectDomainScanTool != null) {
            tools.add(projectDomainScanTool);
            logger.info("DDDExtensionAutoConfiguration#dddCodeactTools 注册项目领域扫描工具");
        }
        if (domainKnowledgeSearchTool != null) {
            tools.add(domainKnowledgeSearchTool);
            logger.info("DDDExtensionAutoConfiguration#dddCodeactTools 注册领域知识搜索工具");
        }
        if (enhancedRequirementAnalyzerTool != null) {
            tools.add(enhancedRequirementAnalyzerTool);
            logger.info("DDDExtensionAutoConfiguration#dddCodeactTools 注册增强版需求分析工具");
        }
        if (incrementalCodeGeneratorTool != null) {
            tools.add(incrementalCodeGeneratorTool);
            logger.info("DDDExtensionAutoConfiguration#dddCodeactTools 注册增量代码生成工具");
        }
        if (llmCodebaseScannerTool != null) {
            tools.add(llmCodebaseScannerTool);
            logger.info("DDDExtensionAutoConfiguration#dddCodeactTools 注册LLM增强代码库扫描工具");
        }
        
        logger.info("DDDExtensionAutoConfiguration#dddCodeactTools 共注册 {} 个DDD工具", tools.size());
        
        return tools;
    }
}

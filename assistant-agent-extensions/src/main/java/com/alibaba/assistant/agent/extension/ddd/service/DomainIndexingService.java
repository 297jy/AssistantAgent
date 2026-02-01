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
package com.alibaba.assistant.agent.extension.ddd.service;

import com.alibaba.assistant.agent.extension.ddd.analyzer.model.DomainComponentSemantics;
import com.alibaba.assistant.agent.extension.ddd.config.DDDExtensionProperties;
import com.alibaba.assistant.agent.extension.ddd.scanner.ProjectDomainScanner;
import com.alibaba.assistant.agent.extension.ddd.scanner.model.DomainScanResult;
import com.alibaba.assistant.agent.extension.ddd.scanner.model.ScannedDomainComponent;
import com.alibaba.assistant.agent.extension.ddd.scanner.model.ScanOptions;
import com.alibaba.assistant.agent.extension.ddd.store.QdrantDomainKnowledgeStore;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;

import java.nio.file.*;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static java.nio.file.StandardWatchEventKinds.*;

/**
 * 领域索引服务 - 应用启动时自动扫描并索引项目代码。
 *
 * <p>该服务在应用启动后自动执行以下操作：
 * <ol>
 * <li>扫描配置的项目目录，识别DDD领域组件</li>
 * <li>使用LLM对每个组件进行语义分析</li>
 * <li>将分析结果存入Qdrant向量数据库</li>
 * <li>支持增量索引（仅分析变更的文件）</li>
 * </ol>
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
public class DomainIndexingService implements ApplicationRunner {

    private static final Logger logger = LoggerFactory.getLogger(DomainIndexingService.class);

    private static final String SYSTEM_PROMPT = """
            你是一位资深的DDD（领域驱动设计）专家和代码架构师，擅长分析Java代码并提取领域语义。
            
            你的任务是分析提供的Java代码，识别其在DDD架构中的角色和业务含义。
            
            分析时请注意：
            1. **领域识别**：根据包结构、类名、注解和业务逻辑推断所属领域
            2. **限界上下文**：识别代码属于哪个业务边界
            3. **组件分类**：判断类是聚合根、实体、值对象、领域服务还是仓库等
            4. **核心功能**：提取类的主要业务能力
            5. **业务规则**：发现代码中隐含的业务约束
            6. **关系分析**：识别与其他领域概念的关联
            
            请以严格的JSON格式输出分析结果。
            """;

    private static final String ANALYSIS_PROMPT_TEMPLATE = """
            请分析以下Java代码的领域语义：
            
            ## 类信息
            - 类名: %s
            - 包名: %s
            - 组件类型: %s
            
            ## 源代码
            ```java
            %s
            ```
            
            ## 输出格式（严格JSON）
            ```json
            {
              "domain": "所属领域（如：订单域、支付域、用户域等）",
              "bounded_context": "限界上下文名称",
              "business_description": "业务含义描述（50-100字）",
              "responsibilities": ["核心职责1", "核心职责2"],
              "business_rules": ["业务规则1", "业务规则2"],
              "key_methods": [
                {"name": "方法名", "description": "方法业务描述"}
              ],
              "related_concepts": [
                {"name": "关联概念", "relationship": "关系类型"}
              ]
            }
            ```
            
            请直接输出JSON，不要包含其他内容。
            """;

    private final ProjectDomainScanner scanner;
    private final ChatModel chatModel;
    private final QdrantDomainKnowledgeStore knowledgeStore;
    private final DDDExtensionProperties properties;
    private final ObjectMapper objectMapper;

    /**
     * 分析执行器 - 单线程串行执行LLM请求
     */
    private final ExecutorService analysisExecutor;

    /**
     * 文件监听执行器
     */
    private ExecutorService watchExecutor;

    /**
     * 文件监听服务
     */
    private WatchService watchService;

    /**
     * 当前监听的项目路径
     */
    private volatile Path watchedProjectPath;

    /**
     * 当前监听的项目ID
     */
    private volatile String watchedProjectId;

    /**
     * 监听状态标志
     */
    private volatile boolean watcherRunning = false;

    /**
     * 文件变更队列（去重）
     */
    private final Set<Path> changedFiles = ConcurrentHashMap.newKeySet();

    /**
     * 变更处理调度器
     */
    private ScheduledExecutorService changeProcessorScheduler;

    public DomainIndexingService(ProjectDomainScanner scanner,
                                  ChatModel chatModel,
                                  QdrantDomainKnowledgeStore knowledgeStore,
                                  DDDExtensionProperties properties) {
        this.scanner = scanner;
        this.chatModel = chatModel;
        this.knowledgeStore = knowledgeStore;
        this.properties = properties;
        this.objectMapper = new ObjectMapper();
        // 单线程执行器，确保LLM请求串行处理
        this.analysisExecutor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "domain-indexing-analyzer");
            t.setDaemon(true);
            return t;
        });
        
        // 文件监听执行器
        this.watchExecutor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "domain-file-watcher");
            t.setDaemon(true);
            return t;
        });
        
        // 变更处理调度器 - 每隔一段时间批量处理变更
        this.changeProcessorScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "domain-change-processor");
            t.setDaemon(true);
            return t;
        });

        logger.info("DomainIndexingService#<init> 领域索引服务初始化完成");
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        DDDExtensionProperties.LLMScannerConfig config = properties.getLlmScanner();

        if (!config.isAutoIndexOnStartup()) {
            logger.info("DomainIndexingService#run 自动索引未启用，跳过启动时索引");
            return;
        }

        String projectPath = config.getIndexProjectPath();
        String projectId = config.getIndexProjectId();

        if (projectPath == null || projectPath.isBlank()) {
            logger.warn("DomainIndexingService#run 未配置索引项目路径(index-project-path)，跳过启动时索引");
            return;
        }

        if (projectId == null || projectId.isBlank()) {
            // 自动生成项目ID
            projectId = generateProjectId(projectPath);
            logger.info("DomainIndexingService#run 自动生成项目ID: {}", projectId);
        }

        Path path = Paths.get(projectPath);
        if (!Files.exists(path) || !Files.isDirectory(path)) {
            logger.error("DomainIndexingService#run 项目路径不存在或不是目录: {}", projectPath);
            return;
        }

        logger.info("DomainIndexingService#run 开始启动时索引，项目路径={}, 项目ID={}", projectPath, projectId);

        // 异步执行索引，不阻塞应用启动
        String finalProjectId = projectId;
        CompletableFuture.runAsync(() -> {
            try {
                indexProject(path, finalProjectId, config);
                
                // 索引完成后启动文件监听
                if (config.isAutoWatch()) {
                    startWatching(path, finalProjectId, config);
                }
            } catch (Exception e) {
                logger.error("DomainIndexingService#run 启动时索引失败", e);
            }
        });
    }

    /**
     * 索引指定项目
     */
    public IndexingResult indexProject(Path projectPath, String projectId, 
                                        DDDExtensionProperties.LLMScannerConfig config) {
        Instant startTime = Instant.now();
        IndexingResult result = new IndexingResult(projectId, projectPath.toString());

        try {
            logger.info("DomainIndexingService#indexProject 开始索引项目: {}", projectPath);

            // 1. 扫描项目
            ScanOptions scanOptions = buildScanOptions(config);
            DomainScanResult scanResult = scanner.scan(projectPath, scanOptions);
            scanResult.setProjectId(projectId);

            List<ScannedDomainComponent> components = scanResult.getAllComponents();
            result.setTotalScanned(components.size());
            logger.info("DomainIndexingService#indexProject 扫描完成，发现 {} 个组件", components.size());

            if (components.isEmpty()) {
                result.setStatus(IndexingStatus.COMPLETED);
                result.setMessage("未发现领域组件");
                return result;
            }

            // 2. 增量索引检查
            List<ScannedDomainComponent> componentsToAnalyze = new ArrayList<>();
            if (config.isIncrementalIndex()) {
                for (ScannedDomainComponent component : components) {
                    String sourceHash = calculateSourceHash(component.getSourceCode());
                    if (knowledgeStore.needsUpdate(component.getClassName(), projectId, sourceHash)) {
                        component.setSourceCodeHash(sourceHash);
                        componentsToAnalyze.add(component);
                    } else {
                        result.incrementSkipped();
                    }
                }
                logger.info("DomainIndexingService#indexProject 增量检查：需分析 {} 个，跳过 {} 个",
                        componentsToAnalyze.size(), result.getSkipped());
            } else {
                componentsToAnalyze = components;
                for (ScannedDomainComponent component : componentsToAnalyze) {
                    component.setSourceCodeHash(calculateSourceHash(component.getSourceCode()));
                }
            }

            if (componentsToAnalyze.isEmpty()) {
                result.setStatus(IndexingStatus.COMPLETED);
                result.setMessage("所有组件已是最新，无需重新分析");
                return result;
            }

            // 3. LLM分析并存储
            List<DomainComponentSemantics> semanticsList = analyzeComponents(
                    componentsToAnalyze, projectId, config, result);

            // 4. 批量存储到Qdrant
            if (!semanticsList.isEmpty()) {
                knowledgeStore.storeAll(semanticsList);
                logger.info("DomainIndexingService#indexProject 存储 {} 个组件语义到Qdrant", semanticsList.size());
            }

            result.setStatus(IndexingStatus.COMPLETED);
            result.setDuration(Duration.between(startTime, Instant.now()));
            result.setMessage(String.format("索引完成：分析 %d 个，成功 %d 个，失败 %d 个，跳过 %d 个",
                    componentsToAnalyze.size(), result.getSucceeded(), result.getFailed(), result.getSkipped()));

            logger.info("DomainIndexingService#indexProject 索引完成: {}", result.getMessage());

        } catch (Exception e) {
            logger.error("DomainIndexingService#indexProject 索引失败", e);
            result.setStatus(IndexingStatus.FAILED);
            result.setMessage("索引失败: " + e.getMessage());
            result.setDuration(Duration.between(startTime, Instant.now()));
        }

        return result;
    }

    /**
     * 分析组件列表
     */
    private List<DomainComponentSemantics> analyzeComponents(
            List<ScannedDomainComponent> components,
            String projectId,
            DDDExtensionProperties.LLMScannerConfig config,
            IndexingResult result) {

        List<DomainComponentSemantics> semanticsList = new ArrayList<>();
        AtomicInteger processedCount = new AtomicInteger(0);
        int total = components.size();

        for (ScannedDomainComponent component : components) {
            try {
                int current = processedCount.incrementAndGet();
                logger.info("DomainIndexingService#analyzeComponents 分析组件 [{}/{}]: {}",
                        current, total, component.getClassName());

                DomainComponentSemantics semantics = analyzeWithLLM(component, projectId, config);
                if (semantics != null) {
                    semanticsList.add(semantics);
                    result.incrementSucceeded();
                } else {
                    // LLM分析失败，使用基础语义
                    semantics = buildBasicSemantics(component, projectId);
                    semanticsList.add(semantics);
                    result.incrementSucceeded();
                }

            } catch (Exception e) {
                logger.error("DomainIndexingService#analyzeComponents 分析组件失败: {}",
                        component.getClassName(), e);
                result.incrementFailed();
                // 降级：使用基础语义
                try {
                    DomainComponentSemantics basicSemantics = buildBasicSemantics(component, projectId);
                    semanticsList.add(basicSemantics);
                } catch (Exception ex) {
                    logger.error("DomainIndexingService#analyzeComponents 构建基础语义也失败", ex);
                }
            }
        }

        return semanticsList;
    }

    /**
     * 使用LLM分析单个组件
     */
    private DomainComponentSemantics analyzeWithLLM(ScannedDomainComponent component,
                                                     String projectId,
                                                     DDDExtensionProperties.LLMScannerConfig config) {
        if (chatModel == null) {
            logger.warn("DomainIndexingService#analyzeWithLLM ChatModel不可用，使用基础语义");
            return buildBasicSemantics(component, projectId);
        }

        try {
            // 截断过长的源代码
            String sourceCode = truncateSourceCode(component.getSourceCode(), config.getMaxCodeLength());

            String userPrompt = String.format(ANALYSIS_PROMPT_TEMPLATE,
                    component.getClassName(),
                    component.getPackageName(),
                    component.getType() != null ? component.getType().getChineseName() : "未知",
                    sourceCode);

            // 调用LLM（使用超时控制）
            Future<ChatResponse> future = analysisExecutor.submit(() ->
                    chatModel.call(new Prompt(List.of(
                            new SystemMessage(SYSTEM_PROMPT),
                            new UserMessage(userPrompt)
                    )))
            );

            ChatResponse response = future.get(config.getLlmTimeoutSeconds(), TimeUnit.SECONDS);
            String responseContent = response.getResult().getOutput().getText();

            // 解析LLM响应
            return parseLLMResponse(responseContent, component, projectId);

        } catch (TimeoutException e) {
            logger.warn("DomainIndexingService#analyzeWithLLM LLM分析超时: {}", component.getClassName());
            return buildBasicSemantics(component, projectId);
        } catch (Exception e) {
            logger.error("DomainIndexingService#analyzeWithLLM LLM分析失败: {}", component.getClassName(), e);
            return buildBasicSemantics(component, projectId);
        }
    }

    /**
     * 解析LLM响应
     */
    private DomainComponentSemantics parseLLMResponse(String response,
                                                       ScannedDomainComponent component,
                                                       String projectId) {
        try {
            String jsonContent = extractJson(response);
            JsonNode root = objectMapper.readTree(jsonContent);

            DomainComponentSemantics.Builder builder = DomainComponentSemantics.builder()
                    .componentId(UUID.randomUUID().toString())
                    .className(component.getClassName())
                    .fullyQualifiedName(component.getFullyQualifiedName())
                    .packageName(component.getPackageName())
                    .type(component.getType())
                    .projectId(projectId)
                    .filePath(component.getFilePath() != null ? component.getFilePath().toString() : null)
                    .sourceCodeHash(component.getSourceCodeHash())
                    .annotations(component.getAnnotations())
                    .analyzedAt(LocalDateTime.now())
                    .analyzedBy("LLM-DomainIndexingService");

            // 从JSON提取字段
            builder.domainContext(getTextOrDefault(root, "domain",
                    getTextOrDefault(root, "bounded_context", inferDomainFromPackage(component.getPackageName()))));
            builder.businessDescription(getTextOrDefault(root, "business_description",
                    "待分析 - " + component.getClassName()));

            // 提取职责列表
            if (root.has("responsibilities")) {
                List<String> responsibilities = new ArrayList<>();
                root.get("responsibilities").forEach(n -> responsibilities.add(n.asText()));
                builder.responsibilities(responsibilities);
            }

            // 提取业务规则
            if (root.has("business_rules")) {
                List<String> rules = new ArrayList<>();
                root.get("business_rules").forEach(n -> rules.add(n.asText()));
                builder.businessRules(rules);
            }

            // 提取关键方法
            if (root.has("key_methods")) {
                List<DomainComponentSemantics.BusinessMethod> methods = new ArrayList<>();
                for (JsonNode methodNode : root.get("key_methods")) {
                    DomainComponentSemantics.BusinessMethod method = new DomainComponentSemantics.BusinessMethod(
                            methodNode.has("name") ? methodNode.get("name").asText() : "",
                            methodNode.has("description") ? methodNode.get("description").asText() : ""
                    );
                    methods.add(method);
                }
                builder.keyMethods(methods);
            }

            // 提取相关概念
            if (root.has("related_concepts")) {
                List<DomainComponentSemantics.RelatedConcept> concepts = new ArrayList<>();
                for (JsonNode conceptNode : root.get("related_concepts")) {
                    DomainComponentSemantics.RelatedConcept concept = new DomainComponentSemantics.RelatedConcept(
                            conceptNode.has("name") ? conceptNode.get("name").asText() : "",
                            conceptNode.has("relationship") ? conceptNode.get("relationship").asText() : ""
                    );
                    concepts.add(concept);
                }
                builder.relatedConcepts(concepts);
            }

            DomainComponentSemantics semantics = builder.build();
            semantics.generateEmbeddingText();
            return semantics;

        } catch (Exception e) {
            logger.warn("DomainIndexingService#parseLLMResponse 解析LLM响应失败: {}", e.getMessage());
            return buildBasicSemantics(component, projectId);
        }
    }

    /**
     * 构建基础语义（LLM不可用时的降级方案）
     */
    private DomainComponentSemantics buildBasicSemantics(ScannedDomainComponent component, String projectId) {
        DomainComponentSemantics semantics = DomainComponentSemantics.builder()
                .componentId(UUID.randomUUID().toString())
                .className(component.getClassName())
                .fullyQualifiedName(component.getFullyQualifiedName())
                .packageName(component.getPackageName())
                .type(component.getType())
                .projectId(projectId)
                .filePath(component.getFilePath() != null ? component.getFilePath().toString() : null)
                .sourceCodeHash(component.getSourceCodeHash())
                .annotations(component.getAnnotations())
                .domainContext(inferDomainFromPackage(component.getPackageName()))
                .businessDescription("待分析 - " + component.getClassName())
                .analyzedAt(LocalDateTime.now())
                .analyzedBy("STATIC-DomainIndexingService")
                .build();

        semantics.generateEmbeddingText();
        return semantics;
    }

    private ScanOptions buildScanOptions(DDDExtensionProperties.LLMScannerConfig config) {
        ScanOptions options = ScanOptions.defaultOptions();

        // 设置包含模式
        String includePackages = config.getIncludePackages();
        if (includePackages != null && !includePackages.isBlank()) {
            options.setIncludePatterns(Arrays.asList(includePackages.split(",")));
        }

        // 设置排除模式
        String excludePackages = config.getExcludePackages();
        if (excludePackages != null && !excludePackages.isBlank()) {
            List<String> existing = new ArrayList<>(options.getExcludePatterns());
            existing.addAll(Arrays.asList(excludePackages.split(",")));
            options.setExcludePatterns(existing);
        }

        return options;
    }

    private String calculateSourceHash(String sourceCode) {
        if (sourceCode == null) return "";
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(sourceCode.getBytes());
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(sourceCode.hashCode());
        }
    }

    private String generateProjectId(String projectPath) {
        Path path = Paths.get(projectPath);
        return path.getFileName().toString().toLowerCase().replaceAll("[^a-z0-9]", "-");
    }

    private String truncateSourceCode(String sourceCode, int maxLength) {
        if (sourceCode == null) return "";
        if (sourceCode.length() <= maxLength) return sourceCode;

        // 尝试保留类声明和方法签名
        StringBuilder sb = new StringBuilder();
        String[] lines = sourceCode.split("\n");

        for (String line : lines) {
            if (sb.length() + line.length() > maxLength) {
                sb.append("\n// ... 代码已截断 ...\n");
                break;
            }

            String trimmed = line.trim();
            // 保留重要的行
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

    private String extractJson(String response) {
        // 尝试从代码块中提取
        if (response.contains("```json")) {
            int start = response.indexOf("```json") + 7;
            int end = response.indexOf("```", start);
            if (end > start) {
                return response.substring(start, end).trim();
            }
        }

        // 尝试提取JSON对象
        int start = response.indexOf("{");
        int end = response.lastIndexOf("}");
        if (start >= 0 && end > start) {
            return response.substring(start, end + 1);
        }

        return response;
    }

    private String getTextOrDefault(JsonNode root, String field, String defaultValue) {
        return root.has(field) ? root.get(field).asText() : defaultValue;
    }

    private String inferDomainFromPackage(String packageName) {
        if (packageName == null || packageName.isEmpty()) return "未知领域";

        String[] parts = packageName.split("\\.");
        for (int i = parts.length - 1; i >= 0; i--) {
            String part = parts[i].toLowerCase();
            if (!part.equals("domain") && !part.equals("model") && !part.equals("entity") &&
                    !part.equals("vo") && !part.equals("event") && !part.equals("service") &&
                    !part.equals("repository") && !part.equals("aggregate") && !part.equals("api") &&
                    !part.equals("controller") && !part.equals("infrastructure") && !part.equals("application")) {
                return capitalize(part) + "域";
            }
        }
        return "核心域";
    }

    private String capitalize(String str) {
        if (str == null || str.isEmpty()) return str;
        return str.substring(0, 1).toUpperCase() + str.substring(1);
    }

    // ============ 文件监听相关方法 ============

    /**
     * 启动文件监听
     */
    public void startWatching(Path projectPath, String projectId, DDDExtensionProperties.LLMScannerConfig config) {
        if (watcherRunning) {
            logger.warn("DomainIndexingService#startWatching 文件监听已在运行中");
            return;
        }

        try {
            this.watchService = FileSystems.getDefault().newWatchService();
            this.watchedProjectPath = projectPath;
            this.watchedProjectId = projectId;
            this.watcherRunning = true;

            // 注册所有需要监听的目录
            registerDirectories(projectPath);

            // 启动监听线程
            watchExecutor.submit(() -> watchForChanges(config));

            // 启动定期处理变更的任务（根据配置的时间间隔批量处理变更）
            int intervalSeconds = config.getWatchIntervalSeconds();
            changeProcessorScheduler.scheduleWithFixedDelay(
                    () -> processChangedFiles(config),
                    intervalSeconds, intervalSeconds, TimeUnit.SECONDS
            );

            logger.info("DomainIndexingService#startWatching 文件监听已启动，监听路径: {}", projectPath);
        } catch (Exception e) {
            logger.error("DomainIndexingService#startWatching 启动文件监听失败", e);
            watcherRunning = false;
        }
    }

    /**
     * 停止文件监听
     */
    public void stopWatching() {
        watcherRunning = false;
        if (watchService != null) {
            try {
                watchService.close();
                logger.info("DomainIndexingService#stopWatching 文件监听已停止");
            } catch (Exception e) {
                logger.error("DomainIndexingService#stopWatching 停止文件监听失败", e);
            }
        }
    }

    /**
     * 递归注册目录监听
     */
    private void registerDirectories(Path start) throws Exception {
        try (Stream<Path> paths = Files.walk(start)) {
            paths.filter(Files::isDirectory)
                    .filter(this::shouldWatchDirectory)
                    .forEach(dir -> {
                        try {
                            dir.register(watchService, ENTRY_CREATE, ENTRY_MODIFY, ENTRY_DELETE);
                            logger.debug("DomainIndexingService#registerDirectories 注册目录: {}", dir);
                        } catch (Exception e) {
                            logger.warn("DomainIndexingService#registerDirectories 注册目录失败: {}", dir, e);
                        }
                    });
        }
    }

    /**
     * 判断是否应该监听该目录
     */
    private boolean shouldWatchDirectory(Path dir) {
        String dirName = dir.getFileName().toString();
        
        // 排除常见的不需要监听的目录
        if (dirName.equals("target") || 
            dirName.equals("build") ||
            dirName.equals(".git") ||
            dirName.equals(".idea") ||
            dirName.equals("node_modules") ||
            dirName.startsWith(".")) {
            return false;
        }
        
        return true;
    }

    /**
     * 监听文件变更
     */
    private void watchForChanges(DDDExtensionProperties.LLMScannerConfig config) {
        logger.info("DomainIndexingService#watchForChanges 文件监听线程已启动");
        
        while (watcherRunning) {
            try {
                WatchKey key = watchService.poll(1, TimeUnit.SECONDS);
                if (key == null) {
                    continue;
                }

                for (WatchEvent<?> event : key.pollEvents()) {
                    WatchEvent.Kind<?> kind = event.kind();

                    if (kind == OVERFLOW) {
                        logger.warn("DomainIndexingService#watchForChanges 文件系统事件溢出");
                        continue;
                    }

                    @SuppressWarnings("unchecked")
                    WatchEvent<Path> ev = (WatchEvent<Path>) event;
                    Path filename = ev.context();
                    Path dir = (Path) key.watchable();
                    Path fullPath = dir.resolve(filename);

                    // 只处理 Java 文件
                    if (isJavaFile(fullPath)) {
                        if (kind == ENTRY_DELETE) {
                            logger.info("DomainIndexingService#watchForChanges 文件删除: {}", fullPath);
                            handleFileDeleted(fullPath);
                        } else {
                            logger.info("DomainIndexingService#watchForChanges 文件变更: {} ({})", fullPath, kind.name());
                            changedFiles.add(fullPath);
                        }
                    }
                }

                boolean valid = key.reset();
                if (!valid) {
                    logger.warn("DomainIndexingService#watchForChanges WatchKey 失效");
                    break;
                }

            } catch (InterruptedException e) {
                logger.info("DomainIndexingService#watchForChanges 文件监听线程被中断");
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                logger.error("DomainIndexingService#watchForChanges 处理文件变更事件失败", e);
            }
        }

        logger.info("DomainIndexingService#watchForChanges 文件监听线程已退出");
    }

    /**
     * 判断是否为 Java 文件
     */
    private boolean isJavaFile(Path path) {
        return path.toString().endsWith(".java");
    }

    /**
     * 处理文件删除事件
     */
    private void handleFileDeleted(Path filePath) {
        try {
            // 从知识库中删除该文件的记录
            String relativePath = watchedProjectPath.relativize(filePath).toString();
            knowledgeStore.deleteByFilePath(watchedProjectId, relativePath);
            logger.info("DomainIndexingService#handleFileDeleted 已删除文件的索引: {}", relativePath);
        } catch (Exception e) {
            logger.error("DomainIndexingService#handleFileDeleted 删除文件索引失败: {}", filePath, e);
        }
    }

    /**
     * 批量处理变更的文件
     */
    private void processChangedFiles(DDDExtensionProperties.LLMScannerConfig config) {
        if (changedFiles.isEmpty()) {
            return;
        }

        // 获取所有变更文件并清空队列
        Set<Path> filesToProcess = new HashSet<>(changedFiles);
        changedFiles.clear();

        logger.info("DomainIndexingService#processChangedFiles 开始处理 {} 个变更文件", filesToProcess.size());

        try {
            List<ScannedDomainComponent> componentsToAnalyze = new ArrayList<>();

            for (Path filePath : filesToProcess) {
                try {
                    if (!Files.exists(filePath)) {
                        logger.warn("DomainIndexingService#processChangedFiles 文件不存在，跳过: {}", filePath);
                        continue;
                    }

                    // 读取文件内容
                    String sourceCode = Files.readString(filePath);
                    String currentHash = calculateSourceHash(sourceCode);

                    // 尝试从单个文件创建组件（简化的解析）
                    ScannedDomainComponent component = scanSingleFile(filePath, sourceCode);
                    
                    if (component == null) {
                        logger.debug("DomainIndexingService#processChangedFiles 文件未识别为领域组件: {}", filePath);
                        continue;
                    }

                    // 检查是否需要更新（MD5 比对）
                    if (knowledgeStore.needsUpdate(component.getClassName(), watchedProjectId, currentHash)) {
                        component.setSourceCodeHash(currentHash);
                        componentsToAnalyze.add(component);
                        logger.info("DomainIndexingService#processChangedFiles 文件需要重新分析: {} (MD5变更)", 
                                component.getClassName());
                    } else {
                        logger.debug("DomainIndexingService#processChangedFiles 文件内容未变更，跳过: {}", 
                                component.getClassName());
                    }

                } catch (Exception e) {
                    logger.error("DomainIndexingService#processChangedFiles 处理文件失败: {}", filePath, e);
                }
            }

            if (componentsToAnalyze.isEmpty()) {
                logger.info("DomainIndexingService#processChangedFiles 没有需要重新分析的文件");
                return;
            }

            // 分析并存储
            IndexingResult result = new IndexingResult(watchedProjectId, watchedProjectPath.toString());
            List<DomainComponentSemantics> semanticsList = analyzeComponents(
                    componentsToAnalyze, watchedProjectId, config, result);

            if (!semanticsList.isEmpty()) {
                knowledgeStore.storeAll(semanticsList);
                logger.info("DomainIndexingService#processChangedFiles 成功更新 {} 个组件的索引", semanticsList.size());
            }

        } catch (Exception e) {
            logger.error("DomainIndexingService#processChangedFiles 批量处理变更文件失败", e);
        }
    }

    /**
     * 扫描单个Java文件，创建组件信息（简化版）
     */
    private ScannedDomainComponent scanSingleFile(Path filePath, String sourceCode) {
        try {
            // 提取类名和包名
            String packageName = extractPackageName(sourceCode);
            String className = extractClassName(sourceCode);
            
            if (className == null) {
                return null;
            }

            String fullyQualifiedName = packageName != null && !packageName.isEmpty() 
                    ? packageName + "." + className 
                    : className;

            // 创建基本的组件信息
            ScannedDomainComponent component = new ScannedDomainComponent();
            component.setClassName(className);
            component.setPackageName(packageName);
            component.setFullyQualifiedName(fullyQualifiedName);
            component.setFilePath(filePath);
            component.setSourceCode(sourceCode);
            
            // 尝试从文件名推断组件类型（简化逻辑）
            component.setType(inferComponentTypeFromName(className));

            return component;

        } catch (Exception e) {
            logger.warn("DomainIndexingService#scanSingleFile 解析文件失败: {}", filePath, e);
            return null;
        }
    }

    /**
     * 从源代码中提取包名
     */
    private String extractPackageName(String sourceCode) {
        String[] lines = sourceCode.split("\n");
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.startsWith("package ")) {
                return trimmed.substring(8, trimmed.indexOf(';')).trim();
            }
        }
        return "";
    }

    /**
     * 从源代码中提取类名
     */
    private String extractClassName(String sourceCode) {
        String[] lines = sourceCode.split("\n");
        for (String line : lines) {
            String trimmed = line.trim();
            // 查找 public class/interface/enum 声明
            if ((trimmed.contains("class ") || trimmed.contains("interface ") || trimmed.contains("enum ")) &&
                (trimmed.startsWith("public ") || trimmed.startsWith("class ") || 
                 trimmed.startsWith("interface ") || trimmed.startsWith("enum "))) {
                
                // 提取类名
                String[] parts = trimmed.split("\\s+");
                for (int i = 0; i < parts.length - 1; i++) {
                    if (parts[i].equals("class") || parts[i].equals("interface") || parts[i].equals("enum")) {
                        String className = parts[i + 1];
                        // 移除泛型参数和实现/继承部分
                        if (className.contains("<")) {
                            className = className.substring(0, className.indexOf("<"));
                        }
                        if (className.contains("{")) {
                            className = className.substring(0, className.indexOf("{"));
                        }
                        return className.trim();
                    }
                }
            }
        }
        return null;
    }

    /**
     * 从类名推断组件类型
     */
    private com.alibaba.assistant.agent.extension.ddd.scanner.model.DomainComponentType inferComponentTypeFromName(String className) {
        if (className == null) {
            return com.alibaba.assistant.agent.extension.ddd.scanner.model.DomainComponentType.UNKNOWN;
        }
        
        String lowerName = className.toLowerCase();
        if (lowerName.endsWith("aggregate") || lowerName.endsWith("aggregateroot")) {
            return com.alibaba.assistant.agent.extension.ddd.scanner.model.DomainComponentType.AGGREGATE_ROOT;
        } else if (lowerName.endsWith("entity")) {
            return com.alibaba.assistant.agent.extension.ddd.scanner.model.DomainComponentType.ENTITY;
        } else if (lowerName.endsWith("vo") || lowerName.contains("value")) {
            return com.alibaba.assistant.agent.extension.ddd.scanner.model.DomainComponentType.VALUE_OBJECT;
        } else if (lowerName.endsWith("service") || lowerName.contains("domainservice")) {
            return com.alibaba.assistant.agent.extension.ddd.scanner.model.DomainComponentType.DOMAIN_SERVICE;
        } else if (lowerName.endsWith("event") || lowerName.contains("domainevent")) {
            return com.alibaba.assistant.agent.extension.ddd.scanner.model.DomainComponentType.DOMAIN_EVENT;
        } else if (lowerName.endsWith("repository")) {
            return com.alibaba.assistant.agent.extension.ddd.scanner.model.DomainComponentType.REPOSITORY;
        }
        
        return com.alibaba.assistant.agent.extension.ddd.scanner.model.DomainComponentType.UNKNOWN;
    }

    /**
     * 关闭服务
     */
    public void shutdown() {
        // 停止文件监听
        stopWatching();
        
        // 关闭变更处理调度器
        if (changeProcessorScheduler != null) {
            changeProcessorScheduler.shutdown();
            try {
                if (!changeProcessorScheduler.awaitTermination(10, TimeUnit.SECONDS)) {
                    changeProcessorScheduler.shutdownNow();
                }
            } catch (InterruptedException e) {
                changeProcessorScheduler.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
        
        // 关闭文件监听执行器
        if (watchExecutor != null) {
            watchExecutor.shutdown();
            try {
                if (!watchExecutor.awaitTermination(10, TimeUnit.SECONDS)) {
                    watchExecutor.shutdownNow();
                }
            } catch (InterruptedException e) {
                watchExecutor.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
        
        // 关闭分析执行器
        analysisExecutor.shutdown();
        try {
            if (!analysisExecutor.awaitTermination(60, TimeUnit.SECONDS)) {
                analysisExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            analysisExecutor.shutdownNow();
            Thread.currentThread().interrupt();
        }
        
        logger.info("DomainIndexingService#shutdown 服务已关闭");
    }

    // ============ 内部类 ============

    /**
     * 索引状态
     */
    public enum IndexingStatus {
        RUNNING, COMPLETED, FAILED
    }

    /**
     * 索引结果
     */
    public static class IndexingResult {
        private final String projectId;
        private final String projectPath;
        private IndexingStatus status = IndexingStatus.RUNNING;
        private String message;
        private int totalScanned;
        private int succeeded;
        private int failed;
        private int skipped;
        private Duration duration;

        public IndexingResult(String projectId, String projectPath) {
            this.projectId = projectId;
            this.projectPath = projectPath;
        }

        public void incrementSucceeded() { succeeded++; }
        public void incrementFailed() { failed++; }
        public void incrementSkipped() { skipped++; }

        // Getters and Setters
        public String getProjectId() { return projectId; }
        public String getProjectPath() { return projectPath; }
        public IndexingStatus getStatus() { return status; }
        public void setStatus(IndexingStatus status) { this.status = status; }
        public String getMessage() { return message; }
        public void setMessage(String message) { this.message = message; }
        public int getTotalScanned() { return totalScanned; }
        public void setTotalScanned(int totalScanned) { this.totalScanned = totalScanned; }
        public int getSucceeded() { return succeeded; }
        public int getFailed() { return failed; }
        public int getSkipped() { return skipped; }
        public Duration getDuration() { return duration; }
        public void setDuration(Duration duration) { this.duration = duration; }

        @Override
        public String toString() {
            return String.format("IndexingResult{projectId='%s', status=%s, total=%d, succeeded=%d, failed=%d, skipped=%d, duration=%s}",
                    projectId, status, totalScanned, succeeded, failed, skipped, duration);
        }
    }
}

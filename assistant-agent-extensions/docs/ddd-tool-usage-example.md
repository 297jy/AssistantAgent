# DDD 工具使用示例（LLM 直接调用）

## 快速开始

### 1. 添加拦截器到 Agent

有两种方式配置拦截器：

#### 方式 A: 自动配置（推荐）

拦截器会自动注册（通过 `DDDAgentAutoConfiguration`），您只需要在构建 Agent 时添加：

```java
@Configuration
public class MyDDDAgentConfig {

    @Bean
    public ReactAgent dddAssistant(
            ChatModel chatModel,
            LLMCodebaseScannerTool scannerTool,
            DDDToolContextInterceptor toolInterceptor) {  // 自动注入
        
        return ReactAgent.builder()
            .name("ddd-assistant")
            .model(chatModel)
            .tools(scannerTool)
            .toolInterceptors(toolInterceptor)  // 添加拦截器
            .systemPrompt("""
                你是一个 DDD（领域驱动设计）分析助手。
                你可以使用 domain_knowledge_retriever 工具来检索项目中的领域知识。
                当用户询问关于领域模型、聚合根、实体等问题时，使用该工具。
                """)
            .build();
    }
}
```

#### 方式 B: 手动创建

```java
@Configuration
public class MyDDDAgentConfig {

    @Bean
    public DDDToolContextInterceptor dddToolContextInterceptor() {
        return new DDDToolContextInterceptor();
    }

    @Bean
    public ReactAgent dddAssistant(
            ChatModel chatModel,
            LLMCodebaseScannerTool scannerTool,
            DDDToolContextInterceptor toolInterceptor) {
        
        return ReactAgent.builder()
            .name("ddd-assistant")
            .model(chatModel)
            .tools(scannerTool)
            .toolInterceptors(toolInterceptor)
            .systemPrompt("...")
            .build();
    }
}
```

### 2. 创建 Controller

```java
@RestController
@RequestMapping("/api/ddd")
public class DDDAnalysisController {

    @Autowired
    private ReactAgent dddAssistant;

    @PostMapping("/analyze")
    public Map<String, Object> analyze(@RequestBody AnalyzeRequest request) {
        // 构建初始状态，包含 project_id
        Map<String, Object> initialState = Map.of(
            "project_id", request.getProjectId(),  // 👈 关键！设置 project_id
            "input", request.getQuery()
        );

        // 执行分析
        OverAllState result = dddAssistant.invoke(initialState);
        
        return Map.of(
            "response", result.value("response").orElse(""),
            "projectId", request.getProjectId()
        );
    }

    @Data
    public static class AnalyzeRequest {
        private String projectId;  // 从请求中获取
        private String query;
    }
}
```

### 3. 配置文件（可选）

如果不想在每个请求中传递 project_id，可以在配置文件中设置默认值：

```yaml
spring:
  ai:
    alibaba:
      codeact:
        extension:
          ddd:
            enabled: true
            tool-context-interceptor:
              enabled: true  # 启用拦截器（默认已启用）
            llm-scanner:
              index-project-id: my-default-project  # 默认项目 ID
              index-project-path: /path/to/project
```

### 4. 测试调用

```bash
curl -X POST http://localhost:8080/api/ddd/analyze \
  -H "Content-Type: application/json" \
  -d '{
    "projectId": "ecommerce-platform",
    "query": "分析订单领域的聚合根和实体"
  }'
```

## 工作流程

```
1. 用户请求 (projectId = "ecommerce-platform")
   ↓
2. Controller 创建 initialState
   Map.of("project_id", "ecommerce-platform", "input", "分析订单领域...")
   ↓
3. dddAssistant.invoke(initialState)
   创建 OverAllState，包含 project_id
   ↓
4. LLM 分析用户请求，决定调用 domain_knowledge_retriever 工具
   ↓
5. AgentToolNode 准备调用工具
   创建 ToolContext (包含 OverAllState)
   ↓
6. DDDToolContextInterceptor 拦截
   从 OverAllState 提取 project_id
   注入到 ToolContext: context.put("project_id", "ecommerce-platform") ✅
   ↓
7. LLMCodebaseScannerTool.doExecute(params, toolContext)
   extractProjectId(toolContext)
   toolContext.getContext().get("project_id") ✅ 成功获取 "ecommerce-platform"
   ↓
8. 使用 project_id 从向量数据库检索领域知识
   ↓
9. 返回结果给 LLM，LLM 整理后返回给用户
```

## 完整示例代码

### Controller

```java
@RestController
@RequestMapping("/api/ddd")
@Slf4j
public class DDDAnalysisController {

    private final ReactAgent dddAssistant;

    public DDDAnalysisController(ReactAgent dddAssistant) {
        this.dddAssistant = dddAssistant;
    }

    /**
     * 分析领域模型
     */
    @PostMapping("/analyze")
    public AnalyzeResponse analyze(@RequestBody AnalyzeRequest request) {
        log.info("收到 DDD 分析请求: projectId={}, query={}", 
            request.getProjectId(), request.getQuery());

        // 构建初始状态
        Map<String, Object> initialState = new HashMap<>();
        initialState.put("project_id", request.getProjectId());
        initialState.put("input", request.getQuery());
        
        // 可选：添加其他上下文
        if (request.getUserId() != null) {
            initialState.put("user_id", request.getUserId());
        }
        if (request.getWorkingDirectory() != null) {
            initialState.put("working_directory", request.getWorkingDirectory());
        }

        // 执行分析
        OverAllState result = dddAssistant.invoke(initialState);
        
        // 提取结果
        String response = result.value("response", String.class).orElse("");
        
        log.info("DDD 分析完成: projectId={}, responseLength={}", 
            request.getProjectId(), response.length());

        return new AnalyzeResponse(
            request.getProjectId(),
            response,
            System.currentTimeMillis()
        );
    }

    /**
     * 获取项目领域概览
     */
    @GetMapping("/projects/{projectId}/overview")
    public OverviewResponse getOverview(@PathVariable String projectId) {
        log.info("获取项目领域概览: projectId={}", projectId);

        Map<String, Object> initialState = Map.of(
            "project_id", projectId,
            "input", "请提供这个项目的领域模型概览，包括主要的限界上下文、聚合根和实体"
        );

        OverAllState result = dddAssistant.invoke(initialState);
        String response = result.value("response", String.class).orElse("");

        return new OverviewResponse(projectId, response);
    }

    // Request/Response DTOs
    
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AnalyzeRequest {
        private String projectId;
        private String query;
        private String userId;
        private String workingDirectory;
    }

    @Data
    @AllArgsConstructor
    public static class AnalyzeResponse {
        private String projectId;
        private String response;
        private long timestamp;
    }

    @Data
    @AllArgsConstructor
    public static class OverviewResponse {
        private String projectId;
        private String overview;
    }
}
```

### Agent 配置

```java
@Configuration
@EnableConfigurationProperties(DDDExtensionProperties.class)
public class DDDAgentConfiguration {

    private static final Logger log = LoggerFactory.getLogger(DDDAgentConfiguration.class);

    @Bean
    public ReactAgent dddAssistant(
            ChatModel chatModel,
            LLMCodebaseScannerTool scannerTool,
            DDDToolContextInterceptor toolInterceptor,
            DDDExtensionProperties properties) {
        
        log.info("创建 DDD 助手 Agent");

        return ReactAgent.builder()
            .name("ddd-assistant")
            .model(chatModel)
            .tools(scannerTool)
            .toolInterceptors(toolInterceptor)
            .systemPrompt(buildSystemPrompt())
            .build();
    }

    private String buildSystemPrompt() {
        return """
            你是一个专业的 DDD（领域驱动设计）分析助手。
            
            你的职责：
            1. 分析项目中的领域模型
            2. 识别聚合根、实体、值对象
            3. 理解限界上下文和领域关系
            4. 提供 DDD 设计建议
            
            可用工具：
            - domain_knowledge_retriever: 从向量数据库检索预索引的领域分析结果
            
            分析步骤：
            1. 理解用户的问题
            2. 使用 domain_knowledge_retriever 检索相关的领域组件
            3. 分析检索结果，识别模式和关系
            4. 提供清晰、结构化的分析报告
            
            注意：
            - 项目标识会自动从上下文中获取，你无需关心
            - 专注于领域模型的分析和建议
            - 使用 DDD 术语和最佳实践
            """;
    }
}
```

### 配置文件

```yaml
# application.yml
spring:
  ai:
    alibaba:
      dashscope:
        api-key: ${DASHSCOPE_API_KEY}
      codeact:
        extension:
          ddd:
            enabled: true
            tool-context-interceptor:
              enabled: true
            llm-scanner:
              # 可选：设置默认项目 ID
              index-project-id: default-project
              index-project-path: /path/to/default/project
              # 自动索引配置
              auto-index-on-startup: true
              include-packages: com.example
              exclude-packages: com.example.test
            vector-store:
              type: qdrant
              qdrant:
                host: localhost
                port: 6334
                collection-name: domain_knowledge
```

## 测试示例

### 示例 1: 分析订单领域

```bash
curl -X POST http://localhost:8080/api/ddd/analyze \
  -H "Content-Type: application/json" \
  -d '{
    "projectId": "ecommerce-platform",
    "query": "分析订单领域的聚合根和实体，以及它们之间的关系"
  }'
```

响应：

```json
{
  "projectId": "ecommerce-platform",
  "response": "根据对项目的分析，订单领域包含以下关键组件：\n\n**聚合根：**\n1. Order（订单）- 订单聚合的根实体...",
  "timestamp": 1706789012345
}
```

### 示例 2: 获取项目概览

```bash
curl http://localhost:8080/api/ddd/projects/ecommerce-platform/overview
```

### 示例 3: 带工作目录的分析

```bash
curl -X POST http://localhost:8080/api/ddd/analyze \
  -H "Content-Type: application/json" \
  -d '{
    "projectId": "my-project",
    "query": "分析支付领域",
    "workingDirectory": "/Users/john/projects/my-project"
  }'
```

## 日志输出

启用 DEBUG 日志后，您会看到完整的调用链：

```
INFO  DDDAnalysisController - 收到 DDD 分析请求: projectId=ecommerce-platform, query=分析订单领域...
INFO  ReactAgent - 开始执行 Agent: ddd-assistant
INFO  AgentLlmNode - LLM 决定调用工具: domain_knowledge_retriever
DEBUG DDDToolContextInterceptor - 工具调用拦截: toolName=domain_knowledge_retriever
INFO  DDDToolContextInterceptor - 注入 project_id: ecommerce-platform
INFO  LLMCodebaseScannerTool - 从用户请求(ToolContext)获取project_id: ecommerce-platform
INFO  LLMCodebaseScannerTool - 使用项目标识=ecommerce-platform
INFO  QdrantDomainKnowledgeStore - 检索项目组件: projectId=ecommerce-platform, topK=20
INFO  LLMCodebaseScannerTool - 从向量库检索成功，项目=ecommerce-platform
INFO  AgentLlmNode - 工具调用完成: domain_knowledge_retriever
INFO  DDDAnalysisController - DDD 分析完成: projectId=ecommerce-platform, responseLength=1523
```

## 故障排查

### 问题 1: project_id 没有正确传递

**症状**: 日志显示使用默认值 "default"

**解决方案**:
1. 确认 Controller 中正确设置了 initialState
2. 检查拦截器是否已注册
3. 启用 DEBUG 日志查看详细信息

```yaml
logging:
  level:
    com.alibaba.assistant.agent.extension.ddd: DEBUG
```

### 问题 2: 拦截器未生效

**症状**: 日志中没有 "DDDToolContextInterceptor" 的输出

**解决方案**:
1. 确认 Agent 构建时添加了 `.toolInterceptors(toolInterceptor)`
2. 检查配置文件中 `tool-context-interceptor.enabled` 是否为 true
3. 确认拦截器 Bean 已创建（查看启动日志）

### 问题 3: 向量库中无数据

**症状**: 返回 "向量库中未找到项目的索引数据"

**解决方案**:
1. 确认已配置 `auto-index-on-startup: true`
2. 检查 `index-project-path` 配置是否正确
3. 查看启动日志，确认索引已完成
4. 使用正确的 project_id（与索引时使用的相同）

## 总结

通过使用 `DDDToolContextInterceptor`，您可以：

✅ 无需修改 GraalCodeExecutor（不执行 Python 代码）  
✅ 自动从用户请求传递 project_id 到工具  
✅ 支持多租户/多项目场景  
✅ 配置简单，开箱即用  
✅ 完全集成 Spring AI 框架

这是 DDD 智能助手的推荐方案！

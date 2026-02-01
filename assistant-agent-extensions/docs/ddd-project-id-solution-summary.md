# DDD 工具 project_id 传递方案总结

## 问题背景

用户的 DDD 智能助手让 LLM 直接调用 DDD 工具（如 `LLMCodebaseScannerTool`），**不需要执行 Python 代码**。
需要实现：从用户请求中获取 `project_id`，如果获取不到，再从配置中获取。

## 最终解决方案

### 核心实现

`LLMCodebaseScannerTool` 直接从 `ToolContext` 中的 `OverAllState` 读取 `project_id`，无需复杂的拦截器注入。

### 优先级顺序

```java
1. ToolContext 直接获取 (通过拦截器注入，可选)
   └─> toolContext.getContext().get("project_id")

2. OverAllState 读取 ⭐ (主要方案)
   └─> state.value("project_id", String.class)

3. 工作目录推断
   └─> state.value("working_directory") -> 提取目录名

4. 配置文件
   └─> dddProperties.getLlmScanner().getIndexProjectId()

5. 系统属性
   └─> System.getProperty("ddd.project.id")

6. 环境变量
   └─> System.getenv("DDD_PROJECT_ID")

7. 默认值
   └─> "default"
```

## 代码实现

### 1. LLMCodebaseScannerTool 的 extractProjectId 方法

```java
private String extractProjectId(ToolContext toolContext) {
    if (toolContext == null || toolContext.getContext() == null) {
        return extractProjectIdFromConfig();
    }

    // 1. 优先从ToolContext中直接获取（由拦截器注入，可选）
    Object projectIdObj = toolContext.getContext().get("project_id");
    if (projectIdObj != null && !projectIdObj.toString().isBlank()) {
        logger.info("从用户请求(ToolContext)获取project_id: {}", projectIdObj);
        return projectIdObj.toString();
    }

    // 2. 从 OverAllState 直接读取 ⭐ (主要方案)
    Object stateObj = toolContext.getContext().get(ToolContextConstants.AGENT_STATE_CONTEXT_KEY);
    if (stateObj instanceof OverAllState) {
        OverAllState state = (OverAllState) stateObj;
        
        // 读取 project_id
        Optional<String> projectIdOpt = state.value("project_id", String.class);
        if (projectIdOpt.isPresent()) {
            logger.info("从OverAllState获取project_id: {}", projectIdOpt.get());
            return projectIdOpt.get();
        }
        
        // 从工作目录推断
        Optional<String> workingDirOpt = state.value("working_directory", String.class);
        if (workingDirOpt.isPresent()) {
            String projectId = extractFromPath(workingDirOpt.get());
            logger.info("从工作目录推断project_id: {}", projectId);
            return projectId;
        }
    }

    // 3-6. 从配置、系统属性、环境变量获取
    return extractProjectIdFromConfig();
}
```

### 2. 用户使用方式

```java
@RestController
@RequestMapping("/api/ddd")
public class DDDController {

    @Autowired
    private ReactAgent dddAssistant;

    @PostMapping("/analyze")
    public String analyze(@RequestParam String projectId, @RequestParam String query) {
        // ⭐ 关键：在 initialState 中设置 project_id
        Map<String, Object> initialState = Map.of(
            "project_id", projectId,  // 👈 这里设置
            "input", query
        );

        // 执行分析
        OverAllState result = dddAssistant.invoke(initialState);
        return result.value("response").orElse("").toString();
    }
}
```

### 3. Agent 配置

```java
@Configuration
public class DDDAgentConfig {

    @Bean
    public ReactAgent dddAssistant(
            ChatModel chatModel,
            LLMCodebaseScannerTool scannerTool) {
        
        return ReactAgent.builder()
            .name("ddd-assistant")
            .model(chatModel)
            .tools(scannerTool)
            .systemPrompt("你是DDD分析助手...")
            .build();
    }
}
```

## 工作流程

```
用户请求
  ├─> projectId = "ecommerce-platform"
  │
  ├─> Controller 创建 initialState
  │     Map.of("project_id", "ecommerce-platform")
  │
  ├─> dddAssistant.invoke(initialState)
  │     OverAllState 包含 project_id ✅
  │
  ├─> LLM 调用 domain_knowledge_retriever 工具
  │
  ├─> AgentToolNode 创建 ToolContext
  │     ToolContext 包含 OverAllState ✅
  │
  ├─> LLMCodebaseScannerTool.doExecute(params, toolContext)
  │     extractProjectId(toolContext)
  │       └─> 从 OverAllState 读取 project_id ✅
  │
  └─> 使用 project_id 检索向量数据库
```

## 关键点说明

### 1. 无需 GraalCodeExecutor

由于不执行 Python 代码，之前在 `GraalCodeExecutor.buildToolContextMap()` 中的实现**对此场景不适用**。

### 2. 无需复杂的拦截器

`DDDToolContextInterceptor` 仅用于日志记录（可选），核心逻辑在工具内部实现。

### 3. ToolContext 包含 OverAllState

Spring AI Alibaba 框架在调用工具时，会自动将 `OverAllState` 放入 `ToolContext`：

```java
// 框架代码（AgentToolNode）
ToolContext toolContext = ToolContext.builder()
    .context(Map.of(
        ToolContextConstants.AGENT_STATE_CONTEXT_KEY, state
    ))
    .build();
```

### 4. 工具直接读取

工具可以直接从 `ToolContext` 访问 `OverAllState`：

```java
OverAllState state = (OverAllState) toolContext.getContext()
    .get(ToolContextConstants.AGENT_STATE_CONTEXT_KEY);

String projectId = state.value("project_id", String.class).orElse(null);
```

## 配置文件（可选）

提供默认值，作为后备方案：

```yaml
spring:
  ai:
    alibaba:
      codeact:
        extension:
          ddd:
            llm-scanner:
              index-project-id: default-project  # 后备默认值
              index-project-path: /path/to/project
```

## 测试验证

### 1. 日志验证

```
INFO  DDDController - 收到分析请求: projectId=ecommerce-platform
INFO  LLMCodebaseScannerTool - 从OverAllState获取project_id: ecommerce-platform
INFO  LLMCodebaseScannerTool - 使用项目标识=ecommerce-platform
INFO  QdrantDomainKnowledgeStore - 检索项目组件成功
```

### 2. 调试验证

在 `extractProjectId` 方法中添加断点，查看：
- `toolContext` 是否包含 `OverAllState`
- `state.value("project_id")` 是否返回正确值

## 与 Python 代码执行场景的对比

| 场景 | project_id 来源 | 实现方式 |
|------|----------------|----------|
| **LLM 直接调用工具** | OverAllState | 工具内部读取 state |
| **Python 代码调用工具** | GraalCodeExecutor 注入 | buildToolContextMap() |

## 总结

对于 DDD 智能助手（LLM 直接调用工具）场景：

✅ **简单直接** - 工具从 OverAllState 读取  
✅ **无需拦截器** - 框架自动传递 state  
✅ **优先级灵活** - 支持多级回退  
✅ **配置友好** - 支持默认值配置  

这是最适合您场景的实现方案！

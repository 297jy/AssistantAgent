# Project ID 写入时机详解

## 整体流程图

```
用户请求
  │
  ├─> 1. 创建 initialState (包含 project_id)
  │      Map<String, Object> initialState = Map.of("project_id", "my-project");
  │
  ├─> 2. 调用 Agent
  │      agent.invoke(query, initialState)
  │      或 agent.stream(query, initialState)
  │
  ├─> 3. OverAllState 初始化
  │      OverAllState 包含了 initialState 中的所有数据
  │      state.value("project_id") -> "my-project"
  │
  ├─> 4. Agent 执行工具 (ExecuteCodeTool)
  │      
  ├─> 5. GraalCodeExecutor.execute()
  │      └─> executeWithGraal(code)
  │          └─> injectCodeactTools(context, registry, language)
  │              │
  │              ├─> 6. buildToolContextMap()
  │              │   从 OverAllState 读取 project_id
  │              │   Map<String, Object> contextMap = new HashMap<>();
  │              │   if (stateBridge.has("project_id")) {
  │              │       contextMap.put("project_id", stateBridge.get("project_id"));
  │              │   }
  │              │
  │              └─> 7. 创建 ToolContext
  │                  ToolContext toolContext = new ToolContext(contextMap);
  │
  └─> 8. 工具调用时使用 ToolContext
      LLMCodebaseScannerTool.doExecute(params, toolContext)
      └─> extractProjectId(toolContext)
          └─> toolContext.getContext().get("project_id")
```

## 详细时机说明

### 时机 1: 用户设置 project_id 到初始状态

**位置**: 应用代码（Controller、Service 等）

```java
@RestController
public class CodeactController {
    
    @Autowired
    private CodeactAgent agent;
    
    @PostMapping("/analyze")
    public String analyze(@RequestParam String projectId, @RequestParam String query) {
        // ⏰ 时机 1: 创建包含 project_id 的初始状态
        Map<String, Object> initialState = new HashMap<>();
        initialState.put("project_id", projectId);  // 👈 这里设置
        initialState.put("input", query);
        
        // 调用 agent
        OverAllState result = agent.invoke(initialState);
        return result.value("response").orElse("").toString();
    }
}
```

### 时机 2: OverAllState 创建/更新

**位置**: `ReactAgent` 或 Agent 框架内部

当调用 `agent.invoke(initialState)` 时：

```java
// Agent 框架内部
public OverAllState invoke(Map<String, Object> initialState) {
    // ⏰ 时机 2: initialState 的数据被复制到 OverAllState
    OverAllState state = OverAllState.of(initialState);
    
    // state 现在包含 project_id
    // state.value("project_id") -> "my-project"
    
    // ... agent 逻辑执行
    return state;
}
```

### 时机 3: GraalCodeExecutor 构造时绑定 StateBridge

**位置**: `GraalCodeExecutor` 构造函数

```java
public GraalCodeExecutor(
        RuntimeEnvironmentManager environmentManager,
        CodeContext codeContext,
        List<ToolCallback> tools,
        OverAllState state,  // 👈 传入包含 project_id 的 state
        ...) {
    
    // ⏰ 时机 3: 创建 StateBridge，绑定 state
    this.stateBridge = new StateBridge(state);  // 👈 这里绑定
    
    // 后续可以通过 stateBridge 访问 state 中的数据
}
```

### 时机 4: 代码执行前注入 CodeactTools

**位置**: `GraalCodeExecutor.executeWithGraal()` -> `injectCodeactTools()`

```java
private Object executeWithGraal(String code) {
    try (Context context = Context.newBuilder("python")...) {
        
        // ⏰ 时机 4: 在执行 Python 代码前注入工具
        if (codeactToolRegistry != null) {
            injectCodeactTools(context, codeactToolRegistry, codeContext.getLanguage());
        }
        
        // 执行 Python 代码
        Value result = context.eval("python", code);
        // ...
    }
}
```

### 时机 5: 构建 ToolContext Map

**位置**: `GraalCodeExecutor.buildToolContextMap()`

```java
private Map<String, Object> buildToolContextMap() {
    Map<String, Object> contextMap = new HashMap<>();
    
    // ⏰ 时机 5: 从 OverAllState (通过 StateBridge) 读取 project_id
    if (stateBridge != null && stateBridge.has("project_id")) {
        Object projectId = stateBridge.get("project_id");  // 👈 从 state 读取
        if (projectId != null) {
            contextMap.put("project_id", projectId);  // 👈 写入到 contextMap
            logger.debug("从OverAllState获取project_id: {}", projectId);
        }
    }
    
    // Fallback 逻辑...
    
    return contextMap;
}
```

### 时机 6: 创建 ToolContext

**位置**: `GraalCodeExecutor.injectCodeactTools()`

```java
private void injectCodeactTools(Context context, CodeactToolRegistry registry, Language language) {
    
    // ⏰ 时机 6: 使用 contextMap 创建 ToolContext
    Map<String, Object> contextMap = buildToolContextMap();  // 从时机 5 获取
    ToolContext toolContext = new ToolContext(contextMap);  // 👈 这里创建！
    
    // 将 ToolContext 传递给工具注册桥
    ToolRegistryBridge bridge = toolRegistryBridgeFactory.create(registry, toolContext);
    context.getBindings("python").putMember("__tool_registry__", bridge);
    
    // 生成 Python 工具代码...
}
```

### 时机 7: Python 代码调用工具

**位置**: Python 环境 -> Java 工具调用

```python
# Python 代码（在 GraalVM 中执行）
result = domain_knowledge_retriever(
    query="订单处理流程",
    top_k=20
)
```

这个 Python 调用会触发：

```java
// ToolRegistryBridge.callTool()
public String callTool(String toolName, String argsJson) {
    CodeactTool tool = registry.getTool(toolName);
    
    // ⏰ 时机 7: 调用工具时传递 ToolContext
    String result = tool.call(argsJson, this.toolContext);  // 👈 传递 ToolContext
    return result;
}
```

### 时机 8: 工具执行时读取 project_id

**位置**: `LLMCodebaseScannerTool.doExecute()`

```java
@Override
protected String doExecute(Map<String, Object> params, ToolContext toolContext) {
    // ⏰ 时机 8: 从 ToolContext 提取 project_id
    String projectId = extractProjectId(toolContext);
    
    logger.info("使用项目标识={}", projectId);
    
    // 使用 project_id 进行向量检索...
}

private String extractProjectId(ToolContext toolContext) {
    if (toolContext != null && toolContext.getContext() != null) {
        // 👈 这里读取！在时机 6 创建时写入的值
        Object projectIdObj = toolContext.getContext().get("project_id");
        if (projectIdObj != null) {
            return projectIdObj.toString();
        }
    }
    // fallback 逻辑...
}
```

## 关键时序总结

| 阶段 | 位置 | 操作 | project_id 状态 |
|------|------|------|----------------|
| **时机 1** | 用户代码 | 设置到 initialState | `Map.of("project_id", "my-project")` |
| **时机 2** | Agent 框架 | 创建 OverAllState | `state.value("project_id") -> "my-project"` |
| **时机 3** | GraalCodeExecutor 构造 | 创建 StateBridge | `stateBridge -> state` |
| **时机 4** | executeWithGraal() | 触发工具注入 | 准备注入 |
| **时机 5** | buildToolContextMap() | 从 state 读取 | `contextMap.put("project_id", ...)` |
| **时机 6** | injectCodeactTools() | 创建 ToolContext | `new ToolContext(contextMap)` ✅ |
| **时机 7** | Python 调用 | 传递 ToolContext | `tool.call(args, toolContext)` |
| **时机 8** | Tool.doExecute() | 读取 project_id | `toolContext.getContext().get("project_id")` ✅ |

## 生命周期说明

### 每次 Agent 调用的生命周期

```
agent.invoke(initialState)
  │
  ├─> 创建 OverAllState (包含 project_id)
  │   生命周期: 整个 agent 调用期间
  │
  ├─> 创建 GraalCodeExecutor (绑定 StateBridge)
  │   生命周期: 整个 agent 调用期间
  │
  └─> 执行代码
      └─> 创建 GraalVM Context (临时)
          生命周期: 单次代码执行
          │
          └─> 注入工具 (创建 ToolContext)
              生命周期: 与 GraalVM Context 相同
              │
              └─> 工具调用 (读取 ToolContext)
                  使用时机: 每次工具被调用
```

### 重要注意事项

1. **ToolContext 的创建时机**: 在每次 Python 代码执行前（`executeWithGraal()` 被调用时）
2. **数据来源**: 从 `OverAllState` -> `StateBridge` -> `ToolContext`
3. **生命周期**: ToolContext 与 GraalVM Context 绑定，在代码执行期间有效
4. **多次执行**: 如果一次 agent 调用中多次执行代码，每次都会重新创建 ToolContext

## 示例：完整调用链

```java
// 1. 用户代码
Map<String, Object> initialState = Map.of("project_id", "ecommerce-app");
agent.invoke("分析订单领域模型", initialState);

// 2. Agent 内部执行
//    - Agent 可能会生成代码
//    - 然后调用 ExecuteCodeTool

// 3. ExecuteCodeTool.apply()
public Response apply(Request request, ToolContext toolContext) {
    // 获取 state
    OverAllState state = (OverAllState) toolContext.getContext()
        .get(ToolContextConstants.AGENT_STATE_CONTEXT_KEY);
    
    // 执行代码
    ExecutionRecord record = executor.execute(request.functionName, request.args);
    // ...
}

// 4. GraalCodeExecutor.execute()
public ExecutionRecord execute(String functionName, Map<String, Object> args) {
    // 构建完整代码
    String completeCode = buildCompleteCode(functionName, args);
    
    // 执行
    Object result = executeWithGraal(completeCode);
    // ...
}

// 5. executeWithGraal()
private Object executeWithGraal(String code) {
    Context context = Context.newBuilder("python").build();
    
    // 👉 关键：这里创建 ToolContext 并注入工具
    injectCodeactTools(context, codeactToolRegistry, language);
    
    // 执行 Python 代码（可能会调用工具）
    Value result = context.eval("python", code);
    // ...
}

// 6. Python 代码调用工具
// result = domain_knowledge_retriever(query="订单")

// 7. ToolRegistryBridge 转发调用
// tool.call(argsJson, toolContext)  // 👈 传递 ToolContext

// 8. LLMCodebaseScannerTool.doExecute()
protected String doExecute(Map<String, Object> params, ToolContext toolContext) {
    // 👉 最终读取 project_id
    String projectId = extractProjectId(toolContext);
    // projectId = "ecommerce-app" ✅
}
```

## 调试建议

如果 `project_id` 没有正确传递，可以在以下位置添加日志：

```java
// 位置 1: 检查初始状态
Map<String, Object> initialState = Map.of("project_id", projectId);
logger.info("初始状态: {}", initialState);

// 位置 2: 检查 OverAllState
state.value("project_id").ifPresent(id -> 
    logger.info("OverAllState 中的 project_id: {}", id));

// 位置 3: 检查 buildToolContextMap 结果
// 在 GraalCodeExecutor.buildToolContextMap() 最后
logger.info("contextMap: {}", contextMap);

// 位置 4: 检查 ToolContext
// 在 LLMCodebaseScannerTool.extractProjectId() 开始
logger.info("ToolContext keys: {}", toolContext.getContext().keySet());
logger.info("ToolContext project_id: {}", toolContext.getContext().get("project_id"));
```

这样就能追踪整个 `project_id` 的传递链路了。

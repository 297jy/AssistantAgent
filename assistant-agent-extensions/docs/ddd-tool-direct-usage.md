# DDD 工具直接调用方案（无需 Python 代码）

## 场景说明

如果您的 DDD 智能助手**不需要**执行 Python 代码，而是让 LLM 直接调用 DDD 工具（如 `LLMCodebaseScannerTool`），那么可以使用更简单的方案。

## 问题分析

在 Spring AI Alibaba 框架中：

1. **AgentToolNode** 负责执行工具调用
2. **ToolContext** 由框架自动创建和传递
3. **OverAllState** 通过 `ToolContextConstants.AGENT_STATE_CONTEXT_KEY` 放入 ToolContext

### 当前 ToolContext 的创建位置

```java
// 在 Spring AI Alibaba 的 AgentToolNode 中（框架代码）
ToolContext toolContext = ToolContext.builder()
    .context(Map.of(
        ToolContextConstants.AGENT_STATE_CONTEXT_KEY, state
    ))
    .build();

// 然后调用工具
tool.apply(request, toolContext);
```

## 解决方案

### 方案 1: 使用 ToolInterceptor 注入 project_id（推荐）

创建一个 `ToolInterceptor` 在工具执行前将 `project_id` 从 `OverAllState` 注入到 `ToolContext`：

```java
package com.alibaba.assistant.agent.extension.ddd.interceptor;

import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.agent.interceptor.ToolInterceptor;
import com.alibaba.cloud.ai.graph.agent.tools.ToolContextConstants;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;

import java.util.HashMap;
import java.util.Map;

/**
 * DDD 工具拦截器 - 将 project_id 从 OverAllState 注入到 ToolContext
 */
public class DDDToolContextInterceptor implements ToolInterceptor {

    private static final Logger logger = LoggerFactory.getLogger(DDDToolContextInterceptor.class);

    @Override
    public ToolContext aroundToolCall(String toolName, String argsJson, ToolContext toolContext) {
        // 从 ToolContext 获取 OverAllState
        OverAllState state = (OverAllState) toolContext.getContext()
            .get(ToolContextConstants.AGENT_STATE_CONTEXT_KEY);
        
        if (state == null) {
            logger.warn("DDDToolContextInterceptor - OverAllState not found in ToolContext");
            return toolContext;
        }

        // 构建增强的 context map
        Map<String, Object> enhancedContext = new HashMap<>(toolContext.getContext());
        
        // 1. 从 state 提取 project_id
        state.value("project_id", String.class).ifPresent(projectId -> {
            enhancedContext.put("project_id", projectId);
            logger.info("DDDToolContextInterceptor - 注入 project_id: {}", projectId);
        });
        
        // 2. 从 state 提取 working_directory
        state.value("working_directory", String.class).ifPresent(workingDir -> {
            enhancedContext.put("working_directory", workingDir);
            logger.debug("DDDToolContextInterceptor - 注入 working_directory: {}", workingDir);
        });

        // 3. 从 state 提取其他可能需要的上下文信息
        state.value("user_id", String.class).ifPresent(userId -> {
            enhancedContext.put("user_id", userId);
        });
        
        // 返回增强的 ToolContext
        return new ToolContext(enhancedContext);
    }

    @Override
    public int getOrder() {
        return 100; // 较高优先级，确保在其他拦截器之前执行
    }
}
```

### 配置拦截器

在 Agent 构建时添加拦截器：

```java
@Configuration
public class DDDAgentConfig {

    @Bean
    public ReactAgent dddAgent(
            ChatModel chatModel,
            LLMCodebaseScannerTool scannerTool,
            DDDExtensionProperties dddProperties) {
        
        // 创建工具拦截器
        DDDToolContextInterceptor toolInterceptor = new DDDToolContextInterceptor();
        
        // 构建 Agent
        return ReactAgent.builder()
            .name("ddd-assistant")
            .model(chatModel)
            .tools(scannerTool)  // DDD 工具
            .toolInterceptors(toolInterceptor)  // 添加拦截器
            .build();
    }
}
```

### 使用方式

```java
@RestController
@RequestMapping("/api/ddd")
public class DDDController {

    @Autowired
    private ReactAgent dddAgent;

    @PostMapping("/analyze")
    public String analyze(@RequestParam String projectId, @RequestParam String query) {
        // 创建初始状态，包含 project_id
        Map<String, Object> initialState = Map.of(
            "project_id", projectId,
            "input", query
        );

        // 调用 Agent
        OverAllState result = dddAgent.invoke(initialState);
        
        return result.value("response").orElse("").toString();
    }
}
```

### 执行流程

```
用户请求 (project_id = "my-project")
  ↓
创建 initialState
  Map.of("project_id", "my-project")
  ↓
调用 dddAgent.invoke(initialState)
  ↓
OverAllState 包含 project_id
  ↓
LLM 决定调用 domain_knowledge_retriever 工具
  ↓
AgentToolNode 创建 ToolContext (包含 OverAllState)
  ↓
DDDToolContextInterceptor 拦截
  从 OverAllState 提取 project_id
  注入到 ToolContext: context.put("project_id", "my-project") ✅
  ↓
LLMCodebaseScannerTool.doExecute(params, toolContext)
  extractProjectId(toolContext)
  toolContext.getContext().get("project_id") ✅ 成功获取
```

---

## 方案 2: 简化版 - 直接从 OverAllState 读取

如果不想使用拦截器，可以修改 `LLMCodebaseScannerTool` 直接从 `ToolContext` 中的 `OverAllState` 读取：

```java
private String extractProjectId(ToolContext toolContext) {
    // 1. 优先从 ToolContext 直接获取（如果有拦截器注入）
    if (toolContext != null && toolContext.getContext() != null) {
        Object projectIdObj = toolContext.getContext().get("project_id");
        if (projectIdObj != null && !projectIdObj.toString().isBlank()) {
            logger.info("从 ToolContext 直接获取 project_id: {}", projectIdObj);
            return projectIdObj.toString();
        }
        
        // 2. 从 OverAllState 读取
        Object stateObj = toolContext.getContext().get(ToolContextConstants.AGENT_STATE_CONTEXT_KEY);
        if (stateObj instanceof OverAllState) {
            OverAllState state = (OverAllState) stateObj;
            Optional<String> projectIdOpt = state.value("project_id", String.class);
            if (projectIdOpt.isPresent()) {
                String projectId = projectIdOpt.get();
                logger.info("从 OverAllState 获取 project_id: {}", projectId);
                return projectId;
            }
        }
        
        // 3. 从工作目录推断
        Object workingDirObj = toolContext.getContext().get("working_directory");
        if (workingDirObj == null && stateObj instanceof OverAllState) {
            OverAllState state = (OverAllState) stateObj;
            workingDirObj = state.value("working_directory").orElse(null);
        }
        
        if (workingDirObj != null) {
            String workingDir = workingDirObj.toString();
            int lastSlash = workingDir.lastIndexOf('/');
            if (lastSlash > 0) {
                String projectId = workingDir.substring(lastSlash + 1);
                logger.info("从工作目录推断 project_id: {}", projectId);
                return projectId;
            }
        }
    }

    // 4. 从配置文件获取
    if (dddProperties != null) {
        DDDExtensionProperties.LLMScannerConfig scannerConfig = dddProperties.getLlmScanner();
        if (scannerConfig != null) {
            String configProjectId = scannerConfig.getIndexProjectId();
            if (configProjectId != null && !configProjectId.isBlank()) {
                logger.info("从配置文件获取 project_id: {}", configProjectId);
                return configProjectId;
            }
        }
    }

    // 5-7. 系统属性、环境变量、默认值...
    // （保持原有逻辑）
}
```

需要添加导入：

```java
import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.agent.tools.ToolContextConstants;
```

---

## 方案对比

| 方案 | 优点 | 缺点 | 推荐场景 |
|------|------|------|----------|
| **方案 1: ToolInterceptor** | - 集中管理上下文注入<br>- 可复用于多个工具<br>- 符合框架设计理念 | - 需要额外的拦截器类 | 有多个 DDD 工具需要 project_id |
| **方案 2: 直接读取 State** | - 简单直接<br>- 无需额外配置 | - 每个工具都需要实现读取逻辑<br>- 代码重复 | 只有少量工具需要 project_id |

---

## 完整示例

### 1. 创建拦截器

```java
// src/main/java/.../ddd/interceptor/DDDToolContextInterceptor.java
@Component
public class DDDToolContextInterceptor implements ToolInterceptor {
    // ... (见上方完整代码)
}
```

### 2. 配置 Agent

```java
@Configuration
public class DDDAgentConfig {
    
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
            .systemPrompt("""
                你是一个 DDD（领域驱动设计）分析助手。
                你可以使用 domain_knowledge_retriever 工具来检索项目中的领域知识。
                """)
            .build();
    }
}
```

### 3. 创建 Controller

```java
@RestController
@RequestMapping("/api/ddd")
public class DDDAnalysisController {

    @Autowired
    private ReactAgent dddAssistant;

    @PostMapping("/analyze")
    public Map<String, Object> analyze(@RequestBody AnalyzeRequest request) {
        // 构建初始状态
        Map<String, Object> initialState = new HashMap<>();
        initialState.put("project_id", request.getProjectId());
        initialState.put("input", request.getQuery());
        
        // 可选：添加其他上下文信息
        if (request.getWorkingDirectory() != null) {
            initialState.put("working_directory", request.getWorkingDirectory());
        }

        // 执行分析
        OverAllState result = dddAssistant.invoke(initialState);
        
        // 返回结果
        return Map.of(
            "response", result.value("response").orElse(""),
            "projectId", request.getProjectId()
        );
    }

    @Data
    public static class AnalyzeRequest {
        private String projectId;
        private String query;
        private String workingDirectory;
    }
}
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

---

## 日志验证

启用日志后，您会看到完整的调用链：

```
INFO  DDDAnalysisController - 收到分析请求: projectId=ecommerce-platform
INFO  ReactAgent - 开始执行 Agent: ddd-assistant
INFO  AgentLlmNode - LLM 决定调用工具: domain_knowledge_retriever
INFO  DDDToolContextInterceptor - 注入 project_id: ecommerce-platform
INFO  LLMCodebaseScannerTool - 从 ToolContext 直接获取 project_id: ecommerce-platform
INFO  LLMCodebaseScannerTool - 使用项目标识=ecommerce-platform
INFO  LLMCodebaseScannerTool - 从向量库检索成功，项目=ecommerce-platform
```

---

## 总结

对于不需要 Python 代码执行的 DDD 场景：

1. ✅ **使用 ToolInterceptor**（推荐）- 在工具调用前注入 project_id
2. ✅ **直接读取 OverAllState** - 在工具内部从 state 读取
3. ❌ **不需要** 修改 GraalCodeExecutor（除非使用 Python 代码）

这样可以保持简单，同时确保 `project_id` 正确传递到工具。

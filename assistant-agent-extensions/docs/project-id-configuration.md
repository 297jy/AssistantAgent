# Project ID 配置说明

## 概述

`project_id` 用于在领域知识检索工具中标识不同的项目，支持从多个来源获取，优先级从高到低依次为：

1. **用户请求中的 project_id**（通过 ToolContext）
2. **工作目录推断**（从 ToolContext 的 working_directory）
3. **配置文件**（application.yml）
4. **系统属性**（-Dddd.project.id）
5. **环境变量**（DDD_PROJECT_ID）
6. **默认值**（"default"）

## 配置方式

### 方式1: 用户请求中传递（推荐）

在调用工具时，通过 OverAllState 传递 project_id：

```java
// 在创建或更新 state 时设置 project_id
OverAllState state = ...;
state.updateState(Map.of("project_id", "my-project-name"));
```

这是**最灵活**的方式，可以根据用户的实际请求动态设置项目ID。

### 方式2: 通过配置文件

在 `application.yml` 或 `application.properties` 中配置：

```yaml
spring:
  ai:
    alibaba:
      codeact:
        extension:
          ddd:
            llm-scanner:
              index-project-id: my-project-name
              index-project-path: /path/to/project
```

或使用 properties 格式：

```properties
spring.ai.alibaba.codeact.extension.ddd.llm-scanner.index-project-id=my-project-name
spring.ai.alibaba.codeact.extension.ddd.llm-scanner.index-project-path=/path/to/project
```

### 方式3: 通过系统属性

启动应用时通过 JVM 参数传递：

```bash
java -Dddd.project.id=my-project-name -jar your-app.jar
```

### 方式4: 通过环境变量

设置环境变量：

```bash
export DDD_PROJECT_ID=my-project-name
java -jar your-app.jar
```

## 工作原理

### 1. GraalCodeExecutor 的增强

在执行代码时，`GraalCodeExecutor` 会自动构建包含项目上下文信息的 `ToolContext`：

```java
private Map<String, Object> buildToolContextMap() {
    Map<String, Object> contextMap = new HashMap<>();
    
    // 1. 从 OverAllState 获取（用户请求）
    if (stateBridge != null && stateBridge.has("project_id")) {
        Object projectId = stateBridge.get("project_id");
        contextMap.put("project_id", projectId);
    }
    
    // 2. 从系统属性获取（fallback）
    if (!contextMap.containsKey("project_id")) {
        String systemProjectId = System.getProperty("ddd.project.id");
        if (systemProjectId != null) {
            contextMap.put("project_id", systemProjectId);
        }
    }
    
    // ... 更多 fallback 逻辑
    
    return contextMap;
}
```

### 2. LLMCodebaseScannerTool 的提取逻辑

`LLMCodebaseScannerTool` 在执行时会按照优先级顺序提取 `project_id`：

```java
private String extractProjectId(ToolContext toolContext) {
    // 1. 优先从 ToolContext 获取（用户请求）
    if (toolContext != null && toolContext.getContext() != null) {
        Object projectIdObj = toolContext.getContext().get("project_id");
        if (projectIdObj != null && !projectIdObj.toString().isBlank()) {
            return projectIdObj.toString();
        }
    }
    
    // 2. 从配置文件获取
    if (dddProperties != null) {
        String configProjectId = dddProperties.getLlmScanner().getIndexProjectId();
        if (configProjectId != null && !configProjectId.isBlank()) {
            return configProjectId;
        }
    }
    
    // 3-5. 系统属性、环境变量、默认值...
}
```

## 使用示例

### 示例1: 动态项目ID（单租户场景）

```java
@RestController
public class CodeactController {
    
    @Autowired
    private CodeactAgent agent;
    
    @PostMapping("/analyze")
    public String analyze(@RequestParam String projectId, @RequestParam String query) {
        // 创建包含 project_id 的初始 state
        Map<String, Object> initialState = new HashMap<>();
        initialState.put("project_id", projectId);
        
        // 执行 agent
        OverAllState result = agent.invoke(query, initialState);
        return result.value("response").orElse("").toString();
    }
}
```

### 示例2: 从工作目录推断

```java
// 在 state 中设置工作目录
Map<String, Object> initialState = new HashMap<>();
initialState.put("working_directory", "/Users/john/projects/my-ecommerce-app");

// project_id 将自动推断为 "my-ecommerce-app"
OverAllState result = agent.invoke(query, initialState);
```

### 示例3: 使用配置文件（多项目部署）

```yaml
# application-prod.yml
spring:
  ai:
    alibaba:
      codeact:
        extension:
          ddd:
            llm-scanner:
              index-project-id: production-project
              index-project-path: /opt/projects/production
```

## 最佳实践

1. **推荐使用动态传递方式**：在多租户或多项目场景下，通过用户请求动态传递 `project_id` 更加灵活。

2. **配置文件作为后备**：在单项目部署场景下，可以在配置文件中设置默认的 `project_id`。

3. **日志监控**：工具在提取 `project_id` 时会记录详细日志，方便排查问题：
   ```
   INFO  LLMCodebaseScannerTool - 从用户请求(ToolContext)获取project_id: my-project
   ```

4. **避免硬编码**：不要在代码中硬编码 `project_id`，而应该通过配置或运行时参数传递。

## 故障排查

如果发现 `project_id` 不符合预期，可以：

1. 检查日志，查看实际使用的 `project_id` 来源：
   ```
   grep "extractProjectId" application.log
   ```

2. 确认 ToolContext 中是否包含 `project_id`：
   ```java
   logger.info("ToolContext keys: {}", toolContext.getContext().keySet());
   ```

3. 验证配置文件是否正确加载：
   ```java
   logger.info("Config project_id: {}", dddProperties.getLlmScanner().getIndexProjectId());
   ```

## 升级说明

如果您之前使用的是旧版本，需要注意：

1. **构造函数变化**：`LLMCodebaseScannerTool` 现在支持注入 `DDDExtensionProperties`：
   ```java
   // 新的构造方式（推荐）
   LLMCodebaseScannerTool tool = new LLMCodebaseScannerTool(knowledgeStore, dddProperties);
   
   // 仍然兼容旧的构造方式
   LLMCodebaseScannerTool tool = new LLMCodebaseScannerTool(knowledgeStore);
   ```

2. **优先级调整**：现在用户请求中的 `project_id` 优先级最高，配置文件优先级高于系统属性。

3. **向后兼容**：所有现有的配置方式仍然有效，不需要强制升级。

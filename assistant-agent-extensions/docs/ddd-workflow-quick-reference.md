# DDD 工作流快速参考

## 🚀 快速开始

### 三步完成 DDD 开发

```
1️⃣ 阶段一：领域建模（DOMAIN MODELING）
   输入：用户需求描述
   输出：子域、限界上下文、聚合、实体、值对象
   确认：说「模型已确认」

2️⃣ 阶段二：业务流程（BUSINESS FLOW）
   输入：确认的领域模型
   输出：业务流程清单（主成功路径 + 异常路径）
   确认：说「流程已确认，开始生成代码」+ 提供现有代码

3️⃣ 阶段三：代码生成（CODE GENERATION）
   输入：确认的领域模型 + 业务流程 + 现有代码
   输出：新建文件 + 修改建议 + 集成说明
```

---

## 📊 阶段详解

### 阶段一：领域建模

**使用的工具**：
1. `EnhancedRequirementAnalyzerTool` - 需求拆解
2. `ContextBoundaryAnalyzerTool` - 边界分析
3. `DomainModelGeneratorTool` - 模型生成

**输出内容**：
```
- 子域定义
  ├─ 核心域（Core Domain）
  ├─ 支撑域（Supporting Domain）
  └─ 通用域（Generic Domain）

- 限界上下文（Bounded Context）
  └─ 聚合（Aggregate）
      ├─ 聚合根（Aggregate Root）
      ├─ 实体（Entity）
      ├─ 值对象（Value Object）
      ├─ 领域事件（Domain Event）
      └─ 领域服务（Domain Service）

- 上下文映射（Context Mapping）
```

**禁止输出**：❌ 流程步骤、状态机、方法签名、代码片段

---

### 阶段二：业务流程梳理

**使用的工具**：
1. `BusinessFlowAnalyzerTool` - 业务流程梳理
2. `StateMachineValidatorTool` - 状态机验证（可选）

**输出内容**：
```
业务流程 {
  流程名称: "创建订单"
  触发条件: "用户发起下单请求"
  涉及聚合: ["Order", "Inventory"]
  主成功场景: [
    {
      描述: "验证订单信息"
      操作对象: "Order聚合根"
      领域行为: "Order.validate()"
      状态变迁: "status: NULL → DRAFT"
      事件触发: null
      约束校验: "商品库存充足"
    },
    ...
  ]
  异常路径: [
    {
      条件: "库存不足"
      补偿行为: "返回库存不足错误，不创建订单"
    }
  ]
  设计理由: {...}
}
```

**禁止输出**：❌ 具体 Java 类、方法实现、Spring 注解

---

### 阶段三：代码生成

**使用的工具**：
1. `ProjectDomainScanTool` - 扫描现有项目（可选）
2. `IncrementalCodeGeneratorTool` - 增量代码生成

**输出内容**：
```
生成结果 {
  新建文件: [
    {
      file_name: "Order.java"
      type: "AGGREGATE_ROOT"
      package_path: "com.example.order.domain.aggregate"
      content: "完整的Java代码"
      reason: "新增订单聚合根"
    }
  ]
  修改文件: [
    {
      file_name: "Order.java"
      changes: [
        {
          change_type: "ADD_FIELD"
          description: "添加积分字段"
          code_snippet: "private Integer pointsUsed;"
          insert_after: "// 属性区域"
        }
      ]
    }
  ]
  集成说明: [
    "需在 OrderApplicationService 中注入 OrderRepository",
    "需配置领域事件监听器处理 OrderCreatedEvent"
  ]
  风险提示: [
    "有 3 个文件需要修改，请仔细审查",
    "建议先在开发分支测试"
  ]
}
```

---

## 🎯 用户交互指令

| 场景 | 用户指令 | 系统响应 |
|------|---------|---------|
| 启动阶段一 | 输入需求描述 | 开始领域建模 |
| 确认阶段一 | `模型已确认` | 进入阶段二 |
| 修改阶段一 | `修改模型：...` | 重新生成模型 |
| 确认阶段二 | `流程已确认，开始生成代码` + 代码片段 | 进入阶段三 |
| 修改阶段二 | `修改流程：...` | 重新梳理流程 |
| 查询现有组件 | 使用 `DomainKnowledgeSearchTool` | 返回相似组件 |
| 暂停流程 | `暂停` / `停止` | 暂停当前流程 |

---

## 🔧 知识库机制

### 自动索引（应用启动时）

```yaml
# application.yml
assistant:
  agent:
    ddd:
      indexing:
        enabled: true
        projects:
          - path: /path/to/project
            project-id: order-system
```

**索引流程**：
```
启动 → 扫描代码 → LLM分析 → 存入Qdrant → 完成
```

### 手动扫描

使用 `ProjectDomainScanTool`：
```json
{
  "project_path": "/Users/yourname/projects/order-service",
  "project_id": "order-system",
  "scan_mode": "full"
}
```

### 检索使用

- **阶段一**：自动检索相似组件，生成复用建议
- **阶段三**：识别现有组件，区分新建 vs 修改

---

## 📈 复用策略

根据相似度自动生成建议：

| 相似度 | 建议动作 | 说明 |
|--------|---------|------|
| ≥ 0.8 | 🟢 直接复用 | 高度相似，建议直接使用现有组件 |
| 0.6 - 0.8 | 🟡 扩展复用 | 部分相似，建议在现有基础上扩展 |
| < 0.6 | 🔴 新建 | 相似度低，建议创建新组件 |

---

## 🛠️ 常用配置

### 最小配置

```yaml
spring:
  ai:
    vectorstore:
      qdrant:
        host: localhost
        port: 6334
    openai:
      api-key: ${OPENAI_API_KEY}

assistant:
  agent:
    ddd:
      enabled: true
```

### 完整配置

```yaml
assistant:
  agent:
    ddd:
      enabled: true
      
      indexing:
        enabled: true
        startup-delay: 5000
        concurrent-threads: 4
        batch-size: 10
        projects:
          - path: /path/to/project-a
            project-id: project-a
            include-packages:
              - com.example.project.domain
            exclude-packages:
              - com.example.project.infrastructure
              
      file-watch:
        enabled: false
        debounce-delay: 2000
```

---

## 🎨 代码风格适配

系统自动检测：

- ✅ **Lombok**：检测到则使用 `@Getter`, `@Setter`, `@NoArgsConstructor`
- ✅ **JPA**：检测到则使用 `@Entity`, `@Table`, `@Id`
- ✅ **包结构**：自动推断 domain、entity、repository 包路径

生成的代码会匹配项目现有风格。

---

## 🚨 常见问题

### Q1: 如何重新开始流程？

**A**: 系统会在用户说出「暂停」、「重新开始」等指令时重置状态。或者等待超时自动重置。

### Q2: 可以跳过某个阶段吗？

**A**: 不可以。三个阶段必须依次完成，每个阶段需用户确认后才能进入下一阶段。这是为了确保输出质量。

### Q3: 如何修改已确认的模型？

**A**: 在阶段二时，可以说「修改模型：...」，系统会重新生成模型。

### Q4: 生成的代码可以直接使用吗？

**A**: 生成的代码是符合 DDD 规范的骨架代码，需要开发者根据具体业务逻辑进行补充和优化。特别是：
- 业务规则的具体实现
- 数据验证逻辑
- 异常处理细节

### Q5: 向量数据库必须是 Qdrant 吗？

**A**: 当前实现基于 Qdrant，但 `DomainKnowledgeStore` 是接口，可以实现其他向量数据库（如 Milvus、Weaviate）的适配器。

### Q6: LLM 调用失败怎么办？

**A**: 系统会记录错误日志。建议：
1. 检查 API Key 是否正确
2. 检查网络连接
3. 如果是速率限制，可以降低并发线程数

---

## 📦 组件清单

### 核心组件
- `DDDPhaseStateManager` - 状态管理
- `DDDPhaseControlHook` - 阶段拦截
- `QdrantDomainKnowledgeStore` - 知识库存储

### 阶段一工具
- `EnhancedRequirementAnalyzerTool` - 需求拆解
- `ContextBoundaryAnalyzerTool` - 边界分析
- `DomainModelGeneratorTool` - 模型生成

### 阶段二工具
- `BusinessFlowAnalyzerTool` - 流程梳理
- `StateMachineValidatorTool` - 状态验证

### 阶段三工具
- `ProjectDomainScanTool` - 项目扫描
- `IncrementalCodeGeneratorTool` - 代码生成

### 辅助组件
- `DomainIndexingService` - 启动时索引
- `ProjectDomainScanner` - 静态扫描
- `DomainSemanticAnalyzer` - 语义分析

---

## 🔗 相关文档

- [完整工作流程文档](./ddd-workflow-overview.md) - 详细的架构和流程说明
- [工具直接使用示例](./ddd-tool-direct-usage.md) - 如何直接调用 DDD 工具
- [项目 ID 配置说明](./project-id-configuration.md) - 如何配置项目 ID
- [文件监听增量索引](./file-watch-incremental-indexing.md) - 实时监控代码变更

---

**最后更新**：2026-02-01  
**版本**：1.0.0

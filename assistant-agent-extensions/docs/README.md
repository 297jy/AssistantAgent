# DDD 扩展文档索引

欢迎使用 DDD（Domain-Driven Design）扩展文档！本目录包含了 DDD 扩展的完整文档，帮助你快速理解和使用该功能。

---

## 📚 文档导航

### 🌟 核心文档（推荐从这里开始）

| 文档 | 描述 | 适合人群 |
|------|------|---------|
| [**工作流快速参考**](./ddd-workflow-quick-reference.md) | 📄 简明扼要的快速参考指南，包含三阶段流程、用户指令、配置示例 | ⭐ 快速上手 |
| [**工作流完整概述**](./ddd-workflow-overview.md) | 📖 详细的架构和流程文档，包含核心理念、组件架构、知识库机制 | ⭐ 深入理解 |
| [**可视化流程图**](./ddd-workflow-diagrams.md) | 📊 使用 Mermaid 绘制的各类流程图，包含状态转换、序列图、数据流等 | ⭐ 可视化学习 |

---

### 🔧 使用指南

| 文档 | 描述 |
|------|------|
| [工具直接使用示例](./ddd-tool-direct-usage.md) | 如何在代码中直接调用 DDD 工具（不通过 LLM） |
| [工具使用示例](./ddd-tool-usage-example.md) | DDD 工具的实际使用示例和最佳实践 |

---

### ⚙️ 配置说明

| 文档 | 描述 |
|------|------|
| [项目 ID 配置说明](./project-id-configuration.md) | 如何配置项目 ID，用于向量数据库的多项目隔离 |
| [项目 ID 写入时机](./project-id-write-timing.md) | 项目 ID 在何时写入，以及如何在运行时传递 |
| [文件监听增量索引](./file-watch-incremental-indexing.md) | 如何启用文件监听，实时更新向量数据库索引 |

---

### 📋 技术方案

| 文档 | 描述 |
|------|------|
| [DDD 项目 ID 方案总结](./ddd-project-id-solution-summary.md) | 项目 ID 设计方案的详细说明和技术细节 |

---

## 🚀 快速开始

### 1. 阅读顺序建议

如果你是**第一次接触** DDD 扩展：

```
1️⃣ [工作流快速参考](./ddd-workflow-quick-reference.md)
     ↓ 了解三阶段流程
     
2️⃣ [可视化流程图](./ddd-workflow-diagrams.md)
     ↓ 查看状态转换图和序列图
     
3️⃣ [工作流完整概述](./ddd-workflow-overview.md)
     ↓ 深入理解架构和组件
     
4️⃣ [项目 ID 配置说明](./project-id-configuration.md)
     ↓ 配置你的项目
     
5️⃣ [工具使用示例](./ddd-tool-usage-example.md)
     ↓ 实际操作
```

如果你想**快速验证功能**：

```
1️⃣ 配置最小依赖（Qdrant + OpenAI API Key）
     ↓
2️⃣ 启动应用，输入需求
     ↓
3️⃣ 按照提示确认每个阶段
     ↓
4️⃣ 查看生成的代码
```

如果你想**在现有项目上使用**：

```
1️⃣ [项目 ID 配置说明](./project-id-configuration.md)
     ↓ 配置自动索引
     
2️⃣ [文件监听增量索引](./file-watch-incremental-indexing.md)
     ↓ 启用实时更新（可选）
     
3️⃣ [工作流快速参考](./ddd-workflow-quick-reference.md)
     ↓ 了解如何复用现有组件
     
4️⃣ 开始输入新需求
```

---

## 💡 核心概念速查

### 三阶段工作流

| 阶段 | 输入 | 输出 | 确认指令 |
|------|------|------|---------|
| **阶段一**<br/>领域建模 | 用户需求描述 | 子域、限界上下文、聚合、实体、值对象 | `模型已确认` |
| **阶段二**<br/>业务流程 | 确认的领域模型 | 业务流程清单（主成功路径 + 异常路径） | `流程已确认，开始生成代码` + 现有代码 |
| **阶段三**<br/>代码生成 | 领域模型 + 业务流程 + 现有代码 | 新建文件 + 修改建议 + 集成说明 | 无需确认 |

### 关键组件

| 组件 | 职责 |
|------|------|
| `DDDPhaseStateManager` | 管理三阶段状态转换 |
| `DDDPhaseControlHook` | 拦截用户输入，控制阶段流转 |
| `QdrantDomainKnowledgeStore` | 向量数据库，存储现有领域模型 |
| `DomainIndexingService` | 应用启动时自动索引项目代码 |
| `EnhancedRequirementAnalyzerTool` | 需求拆解 + 现有组件检索 |
| `IncrementalCodeGeneratorTool` | 增量代码生成（区分新建 vs 修改） |

### 配置示例

```yaml
# 最小配置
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

```yaml
# 完整配置（带自动索引）
assistant:
  agent:
    ddd:
      enabled: true
      indexing:
        enabled: true
        startup-delay: 5000
        projects:
          - path: /path/to/your-project
            project-id: your-project-id
            include-packages:
              - com.example.domain
```

---

## 🎯 常见使用场景

### 场景 1：从零开始新项目

```
用户输入：我想设计一个订单系统，支持下单、支付、退款

系统输出：
  ├─ 阶段一：订单聚合、支付聚合、领域事件
  ├─ 阶段二：创建订单流程、支付流程、退款流程
  └─ 阶段三：Order.java, Payment.java, OrderRepository.java...
```

### 场景 2：在现有项目上增量开发

```
1. 配置自动索引现有项目
2. 系统扫描 + 分析 + 索引到向量数据库
3. 用户输入新需求：增加积分抵扣功能
4. 系统检索现有组件，发现 Order 聚合（相似度 85%）
5. 生成增量修改：
   - 修改 Order.java：添加 pointsUsed 字段
   - 新建 PointsDeductionService.java
   - 集成说明：在 OrderApplicationService 中注入新服务
```

### 场景 3：理解现有项目结构

```
1. 使用 ProjectDomainScanTool 扫描现有项目
2. 系统识别：15 个聚合根、23 个实体、8 个领域服务
3. 输出关键组件清单和领域语义分析
4. 基于现有结构进行新需求开发
```

---

## 📊 工作流可视化

### 状态转换简图

```
INITIAL
   ↓ 用户输入需求
PHASE_ONE_DOMAIN_MODELING
   ↓ 完成领域建模
AWAITING_PHASE_ONE_CONFIRMATION
   ↓ 用户确认「模型已确认」
PHASE_TWO_BUSINESS_FLOW
   ↓ 完成流程梳理
AWAITING_PHASE_TWO_CONFIRMATION
   ↓ 用户确认「流程已确认，开始生成代码」+ 现有代码
PHASE_THREE_CODE_GENERATION
   ↓ 完成代码生成
COMPLETED
```

详细的流程图请查看 [可视化流程图文档](./ddd-workflow-diagrams.md)。

---

## 🔗 相关资源

### 外部依赖

- [Qdrant](https://qdrant.tech/) - 向量数据库
- [Spring AI](https://spring.io/projects/spring-ai) - AI 集成框架
- [OpenAI API](https://platform.openai.com/) - 大语言模型

### 推荐阅读

- 《领域驱动设计》（Domain-Driven Design）- Eric Evans
- 《实现领域驱动设计》（Implementing Domain-Driven Design）- Vaughn Vernon

---

## ❓ 常见问题

### Q1: 必须安装 Qdrant 吗？

**A**: 是的，当前实现依赖 Qdrant 作为向量数据库。你可以使用 Docker 快速启动：

```bash
docker run -p 6333:6333 -p 6334:6334 qdrant/qdrant
```

### Q2: 可以跳过某个阶段吗？

**A**: 不可以。三个阶段必须依次完成，这是为了确保领域模型的纯粹性和输出质量。

### Q3: 生成的代码可以直接使用吗？

**A**: 生成的代码是符合 DDD 规范的骨架代码，需要根据具体业务逻辑进行补充：
- 业务规则的具体实现
- 数据验证逻辑
- 异常处理细节

### Q4: 如何更新现有组件的索引？

**A**: 有两种方式：
1. 重启应用（如果配置了 `indexing.enabled: true`）
2. 启用文件监听（`file-watch.enabled: true`），实时更新

### Q5: 支持哪些 LLM？

**A**: 基于 Spring AI，理论上支持所有 Spring AI 支持的模型：
- OpenAI (GPT-3.5, GPT-4)
- Azure OpenAI
- Anthropic Claude
- 本地模型（通过 Ollama）

---

## 🤝 贡献

如果你发现文档有误或有改进建议，欢迎：

1. 提交 Issue
2. 发起 Pull Request
3. 联系开发团队

---

## 📝 文档版本

- **当前版本**：1.0.0
- **最后更新**：2026-02-01
- **维护团队**：Assistant Agent Team

---

## 📄 许可证

本文档和代码遵循 Apache License 2.0。详见项目根目录的 `LICENSE` 文件。

---

**祝你使用愉快！** 🎉

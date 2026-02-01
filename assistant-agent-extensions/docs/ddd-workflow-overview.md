# DDD 扩展整体工作流程

## 📋 目录

- [概述](#概述)
- [核心理念](#核心理念)
- [三阶段工作流](#三阶段工作流)
  - [阶段一：领域建模](#阶段一领域建模)
  - [阶段二：业务流程梳理](#阶段二业务流程梳理)
  - [阶段三：代码生成](#阶段三代码生成)
- [核心组件架构](#核心组件架构)
- [知识库机制](#知识库机制)
- [完整使用流程](#完整使用流程)
- [配置说明](#配置说明)

---

## 概述

DDD 扩展是一个基于 **领域驱动设计（Domain-Driven Design）** 的智能代码生成系统，采用 **ReAct（推理+行动）** 范式，通过三阶段渐进式工作流，从用户需求出发，逐步完成领域建模、业务流程梳理和增量代码生成。

### 核心特性

- **三阶段工作流**：领域建模 → 业务流程 → 代码生成，每阶段需用户确认后进入下一阶段
- **向量知识库**：基于 Qdrant 存储现有领域模型，支持语义检索和增量建模
- **增量代码生成**：识别现有组件，仅生成必要的新代码或修改建议
- **LLM 语义分析**：使用大语言模型理解业务语义，提取领域概念
- **状态管理**：支持多会话并发，独立维护每个会话的阶段状态

---

## 核心理念

### 1. 阶段分离原则

每个阶段有明确的职责边界：

- **阶段一**：仅输出**静态结构**（聚合、实体、值对象），禁止输出流程、步骤、方法签名
- **阶段二**：仅输出**行为语义**（领域行为、状态变迁），禁止输出 Java 类、Spring 注解
- **阶段三**：基于前两阶段的确认结果，生成**具体代码实现**

### 2. 用户确认机制

每个阶段完成后进入"等待确认"状态，用户通过特定指令确认后才进入下一阶段：

- **阶段一确认**：用户说「模型已确认」
- **阶段二确认**：用户说「流程已确认，开始生成代码」+ 提供现有代码片段

### 3. 增量建模支持

通过向量知识库检索现有领域模型，避免重复设计：

- 扫描现有项目代码，使用 LLM 提取语义信息
- 存入 Qdrant 向量数据库，支持基于描述的语义检索
- 在新需求分析时自动匹配现有组件，给出复用建议

---

## 三阶段工作流

### 阶段一：领域建模

#### 目标
从原始需求中识别领域概念，构建静态领域模型。

#### 输入
- 用户的原始需求描述
- （可选）项目 ID，用于检索现有领域模型

#### 处理流程

```
用户输入需求
    ↓
[DDDPhaseControlHook] 检测到首次输入，启动阶段一
    ↓
[EnhancedRequirementAnalyzerTool] 需求拆解
    - 提取参与者、场景、名词（实体候选）、动词（行为候选）、业务规则
    - 从向量数据库检索相似组件，生成复用建议
    ↓
[ContextBoundaryAnalyzerTool] 上下文边界分析
    - 识别限界上下文
    - 建议聚合划分
    - 分析上下文间关系（共享内核、客户-供应商等）
    ↓
[DomainModelGeneratorTool] 领域模型生成
    - 生成子域定义（核心域、支撑域、通用域）
    - 生成限界上下文和聚合结构
    - 定义实体、值对象、领域事件、领域服务
    - 输出格式化的模型描述
    ↓
[DDDPhaseStateManager] 标记阶段一完成，进入等待确认状态
    ↓
输出领域模型，提示用户「模型已确认」进入阶段二
```

#### 输出
- **子域定义**：核心域、支撑域、通用域及划分依据
- **限界上下文**：每个上下文包含的聚合列表
- **聚合结构**：
  - 聚合根（Aggregate Root）
  - 实体（Entity）：含 ID 属性
  - 值对象（Value Object）：不可变对象
  - 领域事件（Domain Event）：触发时机
  - 领域服务（Domain Service）：跨聚合逻辑
- **上下文映射**：上下文间的协作关系

#### 关键约束
- ⚠️ **严禁输出**：流程步骤、状态机、方法签名、任何代码片段
- ✅ **仅输出**：静态结构定义和概念解释

---

### 阶段二：业务流程梳理

#### 目标
基于确认的领域模型，梳理核心业务流程和领域行为。

#### 输入
- 用户确认的领域模型（阶段一输出）
- 原始需求文本（用于交叉验证）

#### 处理流程

```
用户确认阶段一输出
    ↓
[DDDPhaseControlHook] 检测到「模型已确认」，进入阶段二
    ↓
[BusinessFlowAnalyzerTool] 业务流程梳理
    - 识别核心业务场景
    - 为每个聚合生成 CRUD 流程
    - 分析跨聚合协调流程
    - 定义主成功路径 + 异常路径
    ↓
[StateMachineValidatorTool] 状态机验证（可选）
    - 验证状态变迁的完整性
    - 检查是否有不可达状态
    - 确认事件触发链路
    ↓
[DDDPhaseStateManager] 标记阶段二完成，进入等待确认状态
    ↓
输出业务流程清单，提示用户「流程已确认，开始生成代码」+ 提供现有代码
```

#### 输出
每个业务流程包含：

- **流程名称**：如"创建订单"、"更新订单"
- **触发条件**：什么情况下启动流程
- **涉及聚合**：主聚合和辅助聚合
- **主成功场景**：
  - 步骤描述（做什么）
  - 操作对象（谁来做）
  - 领域行为（方法语义，如 `Order.create()`）
  - 状态变迁（如 `status: DRAFT → CREATED`）
  - 事件触发（触发哪些领域事件）
  - 约束校验（需要满足的前置条件）
- **异常路径**：
  - 异常条件
  - 补偿行为
- **设计理由**：为什么这样划分聚合边界

#### 关键约束
- ⚠️ **严禁输出**：具体 Java 类、方法实现、Spring 注解
- ✅ **仅输出**：领域行为语义和业务逻辑描述

---

### 阶段三：代码生成

#### 目标
基于确认的领域模型和业务流程，在现有代码基础上生成增量 DDD 代码。

#### 输入
- 用户确认的领域模型（阶段一输出）
- 用户确认的业务流程（阶段二输出）
- 用户提供的现有代码片段或项目路径
- 项目 ID（用于查询现有组件）

#### 处理流程

```
用户确认阶段二输出 + 提供现有代码
    ↓
[DDDPhaseControlHook] 检测到「流程已确认」+ 代码片段，进入阶段三
    ↓
[ProjectDomainScanTool] 扫描现有项目（可选）
    - 识别现有的聚合根、实体、值对象等
    - 使用 LLM 提取语义信息
    - 存入向量数据库
    ↓
[IncrementalCodeGeneratorTool] 增量代码生成
    - 区分新建文件 vs 修改现有文件
    - 匹配现有组件（通过类名或语义相似度）
    - 生成新建文件的完整代码
    - 对已存在文件生成修改片段（添加字段、方法）
    - 提供集成说明和风险提示
    ↓
[DDDPhaseStateManager] 标记流程完成
    ↓
输出生成结果：新建文件列表、修改建议、集成说明
```

#### 输出

**1. 新建文件列表**
- 文件名、类型（聚合根/实体/值对象等）
- 包路径
- 完整代码内容（符合项目代码风格）
- 生成原因

**2. 修改文件列表**
- 文件名、路径
- 修改类型（添加字段/添加方法/扩展功能）
- 具体修改片段
- 插入位置提示

**3. 集成说明**
- 需要注入的 Repository
- 需要配置的事件监听器
- 需要修改的配置文件

**4. 风险提示**
- 修改文件数量警告
- 需要人工审查的地方
- 测试建议

#### 关键特性
- **代码风格适配**：自动检测项目是否使用 Lombok、JPA，生成匹配的代码
- **包路径推断**：根据现有项目结构推断正确的包路径
- **增量生成**：仅生成必要的新代码，避免覆盖现有逻辑

---

## 核心组件架构

### 1. 状态管理层

#### DDDPhaseStateManager
**职责**：管理 DDD 三阶段工作流的状态转换

**核心功能**：
- 维护会话级别的阶段状态（支持多会话并发）
- 验证阶段转换合法性（如只能从 INITIAL 进入阶段一）
- 提供阶段引导提示文本
- 检测用户确认指令（`模型已确认`、`流程已确认`等）

**状态枚举**：
```java
INITIAL                        // 初始化
PHASE_ONE_DOMAIN_MODELING      // 阶段一：领域建模
AWAITING_PHASE_ONE_CONFIRMATION // 等待阶段一确认
PHASE_TWO_BUSINESS_FLOW        // 阶段二：业务流程
AWAITING_PHASE_TWO_CONFIRMATION // 等待阶段二确认
PHASE_THREE_CODE_GENERATION    // 阶段三：代码生成
COMPLETED                      // 已完成
```

#### DDDPhaseControlHook
**职责**：在 Agent 执行前拦截，控制阶段流转

**核心功能**：
- 检测用户输入是否为确认指令
- 自动启动阶段一（用户首次输入需求时）
- 将阶段引导信息注入到 System Message
- 传递阶段状态给工具使用

**生命周期**：
```
@HookPositions(HookPosition.BEFORE_AGENT)
每次 Agent 执行前被调用
```

---

### 2. 工具层

#### 阶段一工具

##### EnhancedRequirementAnalyzerTool
- **输入**：原始需求文本、项目 ID（可选）
- **输出**：
  - 参与者（用户角色）
  - 业务场景列表
  - 名词（实体候选）
  - 动词（行为候选）
  - 业务规则
  - 现有组件匹配结果（如果指定项目 ID）
  - 复用建议

##### ContextBoundaryAnalyzerTool
- **输入**：需求拆解结果
- **输出**：
  - 限界上下文建议
  - 聚合划分建议
  - 上下文关系（共享内核、客户-供应商等）

##### DomainModelGeneratorTool
- **输入**：上下文边界分析结果
- **输出**：完整的领域模型（子域、限界上下文、聚合、实体、值对象、领域事件、领域服务）

#### 阶段二工具

##### BusinessFlowAnalyzerTool
- **输入**：确认的领域模型、原始需求
- **输出**：业务流程清单（主成功场景 + 异常路径）

##### StateMachineValidatorTool（可选）
- **输入**：业务流程清单
- **输出**：状态机验证结果

#### 阶段三工具

##### ProjectDomainScanTool
- **输入**：项目路径、项目 ID、扫描选项
- **功能**：
  - 扫描项目识别 DDD 组件
  - 调用 LLM 进行语义分析
  - 存入向量数据库
- **输出**：扫描统计和关键组件列表

##### IncrementalCodeGeneratorTool
- **输入**：领域模型、业务流程、项目 ID、代码库扫描结果
- **输出**：
  - 新建文件列表（含完整代码）
  - 修改文件建议（含修改片段）
  - 集成说明
  - 风险提示

#### 辅助工具

##### DomainKnowledgeSearchTool
- **功能**：从向量数据库检索相关领域组件
- **使用场景**：在任何阶段查询现有设计

##### LLMCodebaseScannerTool
- **功能**：使用 LLM 扫描代码库，识别技术特征
- **输出**：包结构、代码风格、框架使用情况

---

### 3. 知识库层

#### DomainKnowledgeStore（接口）
定义向量数据库操作的标准接口：

```java
- indexComponents()         // 批量索引组件
- searchByRequirement()     // 基于需求文本检索
- searchByDescription()     // 基于描述检索
- findAllByProject()        // 获取项目所有组件
- deleteByProject()         // 删除项目索引
```

#### QdrantDomainKnowledgeStore（实现）
基于 Qdrant 向量数据库的实现：

**核心功能**：
- 使用 EmbeddingModel 将组件描述转为向量
- 支持基于语义的相似度检索
- 按项目 ID 隔离数据
- 自动创建 Collection

**存储内容**：
- 类名、包名、文件路径
- 组件类型（聚合根/实体/值对象等）
- 业务描述（中文）
- 职责列表
- 领域上下文
- 关联概念
- 业务规则

#### DomainIndexingService
**职责**：应用启动时自动索引项目代码

**工作流程**：
```
应用启动
    ↓
读取配置的项目路径列表
    ↓
使用 ProjectDomainScanner 扫描每个项目
    ↓
使用 DomainSemanticAnalyzer (基于 LLM) 分析每个组件
    ↓
批量写入 DomainKnowledgeStore
    ↓
支持增量更新（检测文件变化）
    ↓
启动文件监听（可选，监控代码变更实时更新索引）
```

---

### 4. 扫描和分析层

#### ProjectDomainScanner
**职责**：静态扫描项目目录，识别 DDD 组件

**检测规则**：
- **聚合根**：`@AggregateRoot` 注解，或类名包含 "Aggregate"
- **实体**：`@Entity` 注解，且有 ID 字段
- **值对象**：`@Embeddable` 注解，或类名包含 "VO"
- **领域服务**：类名以 "DomainService" 结尾
- **领域事件**：类名以 "Event" 结尾
- **仓库**：接口名以 "Repository" 结尾

**输出**：
- 组件清单（类型、路径、包名）
- 包结构分析
- 检测方法记录（注解/命名约定/启发式）

#### DomainSemanticAnalyzer
**职责**：使用 LLM 分析代码的业务语义

**输入**：
- 扫描到的组件（类名、包名、源代码）

**输出**：
- 所属领域（如订单域、支付域）
- 限界上下文
- 业务描述（中文）
- 核心职责列表
- 关联概念
- 业务规则

**实现**：
- 构建专门的提示词模板
- 调用 ChatModel 进行分析
- 解析 JSON 格式的分析结果

---

## 知识库机制

### 索引流程

```
启动时索引：
    ↓
[DomainIndexingService] 读取配置的项目列表
    ↓
遍历每个项目：
    ├─ [ProjectDomainScanner] 扫描识别组件
    ├─ [DomainSemanticAnalyzer] LLM 语义分析
    ├─ 构建 DomainComponentSemantics 对象
    └─ [QdrantDomainKnowledgeStore] 批量写入向量数据库
    ↓
（可选）启动文件监听，增量更新索引
```

### 检索流程

```
阶段一：需求分析
    ↓
[EnhancedRequirementAnalyzerTool] 提取名词
    ↓
遍历每个名词：
    ├─ searchByDescription(名词, project_id, top_k=3)
    ├─ 计算相似度
    └─ 根据相似度生成建议：
        - ≥ 0.8：直接复用
        - 0.6-0.8：扩展复用
        - < 0.6：新建
    ↓
整体需求文本：
    └─ searchByRequirement(需求全文, project_id, top_k=5)
        └─ 找到相关组件作为参考
```

### 向量化策略

**嵌入字段**：组合以下字段生成向量
```java
String embeddingText = 
    "类名: " + className + "\n" +
    "业务描述: " + businessDescription + "\n" +
    "职责: " + String.join(", ", responsibilities) + "\n" +
    "领域上下文: " + domainContext;
```

**元数据存储**：
- `project_id`：用于过滤
- `component_type`：组件类型
- `file_path`：源文件路径
- `package_name`：包名

---

## 完整使用流程

### 场景一：从零开始新项目

```
1. 启动应用（无需预先索引）
    ↓
2. 用户输入需求：
   "我想设计一个订单系统，支持下单、支付、发货、退款"
    ↓
3. 系统启动阶段一：领域建模
    ├─ 拆解需求：识别订单、支付、物流、退款等概念
    ├─ 分析边界：订单上下文、支付上下文
    └─ 生成模型：订单聚合、支付聚合、领域事件
    ↓
4. 输出领域模型，等待用户确认
    ↓
5. 用户确认："模型已确认"
    ↓
6. 系统进入阶段二：业务流程梳理
    ├─ 生成"创建订单"流程
    ├─ 生成"支付订单"流程
    └─ 生成"退款"流程
    ↓
7. 输出业务流程，等待用户确认
    ↓
8. 用户确认："流程已确认，开始生成代码" + 提供基础包结构代码
    ↓
9. 系统进入阶段三：代码生成
    ├─ 检测代码风格（是否使用 Lombok、JPA）
    ├─ 生成新文件：Order.java, OrderRepository.java, OrderCreatedEvent.java...
    └─ 生成集成说明
    ↓
10. 输出生成结果，用户审查后应用到项目
```

### 场景二：在现有项目基础上增量开发

```
1. 启动应用，配置自动索引现有项目
   application.yml:
     ddd:
       indexing:
         enabled: true
         projects:
           - path: /path/to/existing-project
             project-id: order-system
    ↓
2. [DomainIndexingService] 自动扫描 + 分析 + 索引到向量数据库
    ↓
3. 用户输入新需求：
   "在订单系统中增加积分抵扣功能"
    ↓
4. 系统启动阶段一（增强模式）：
    ├─ 拆解需求：识别"积分"、"抵扣"等概念
    ├─ 检索现有组件：发现现有的 Order 聚合
    └─ 生成复用建议：
        "Order 聚合已存在（相似度 85%），建议扩展现有聚合"
    ↓
5. 生成增强的领域模型，标注哪些是复用、哪些是新增
    ↓
6. 用户确认后，进入阶段二：
    ├─ 梳理"积分抵扣"业务流程
    └─ 分析与现有"支付订单"流程的交互
    ↓
7. 用户确认后，进入阶段三：
    ├─ 识别需要修改的文件：Order.java
    ├─ 生成修改片段：
        - 添加字段：private Integer pointsUsed;
        - 添加方法：public void applyPoints(int points) {...}
    ├─ 生成新文件：PointsDeductionService.java
    └─ 生成集成说明：需要在 OrderApplicationService 中注入新服务
    ↓
8. 输出增量生成结果，明确标注修改位置
```

### 场景三：主动扫描现有项目

```
1. 用户希望先了解现有项目结构
    ↓
2. 使用 ProjectDomainScanTool：
   {
     "project_path": "/path/to/project",
     "project_id": "order-system",
     "scan_mode": "full"
   }
    ↓
3. 系统扫描 + 分析 + 索引
    ↓
4. 输出扫描摘要：
   - 识别到 15 个聚合根
   - 识别到 23 个实体
   - 识别到 8 个领域服务
   - 关键组件：Order, Payment, Shipment...
    ↓
5. 后续进行新需求开发时，自动匹配这些现有组件
```

---

## 配置说明

### 基础配置

```yaml
spring:
  ai:
    # 向量数据库配置
    vectorstore:
      qdrant:
        host: localhost
        port: 6334
        collection-name: domain_knowledge
        
    # Embedding 模型配置
    embedding:
      transformer:
        enabled: true
        
    # 聊天模型配置
    openai:
      api-key: ${OPENAI_API_KEY}
      chat:
        model: gpt-4

# DDD 扩展配置
assistant:
  agent:
    ddd:
      # 是否启用 DDD 扩展
      enabled: true
      
      # 启动时索引配置
      indexing:
        enabled: true
        # 启动时延迟（毫秒）
        startup-delay: 5000
        # 并发线程数
        concurrent-threads: 4
        # 批量索引大小
        batch-size: 10
        # 要索引的项目列表
        projects:
          - path: /Users/yourname/projects/order-service
            project-id: order-system
            include-packages:
              - com.example.order.domain
            exclude-packages:
              - com.example.order.infrastructure
              
      # 文件监听配置（可选）
      file-watch:
        enabled: false
        # 监听延迟（毫秒）
        debounce-delay: 2000
```

### 工具配置

DDD 工具会自动注册到 Agent，无需额外配置。如需禁用特定工具：

```java
@Configuration
public class CustomDDDConfiguration {
    
    @Bean
    @ConditionalOnProperty(name = "assistant.agent.ddd.tools.requirement-analyzer.enabled", havingValue = "true", matchIfMissing = true)
    public EnhancedRequirementAnalyzerTool requirementAnalyzerTool(DomainKnowledgeStore store) {
        return new EnhancedRequirementAnalyzerTool(store);
    }
}
```

### Hook 和拦截器配置

```java
@Configuration
public class DDDAgentAutoConfiguration {
    
    @Bean
    public DDDPhaseControlHook dddPhaseControlHook(
            DDDPhaseStateManager stateManager,
            DDDExtensionProperties properties) {
        return new DDDPhaseControlHook(stateManager, properties);
    }
    
    @Bean
    public DDDToolContextInterceptor dddToolContextInterceptor() {
        return new DDDToolContextInterceptor();
    }
}
```

---

## 附录

### A. 关键类清单

| 类名 | 包路径 | 职责 |
|------|--------|------|
| `DDDPhaseStateManager` | `ddd` | 阶段状态管理 |
| `DDDPhaseControlHook` | `ddd.hook` | 阶段控制拦截器 |
| `EnhancedRequirementAnalyzerTool` | `ddd.tools` | 需求拆解工具 |
| `DomainModelGeneratorTool` | `ddd.tools` | 领域模型生成工具 |
| `BusinessFlowAnalyzerTool` | `ddd.tools` | 业务流程梳理工具 |
| `IncrementalCodeGeneratorTool` | `ddd.tools` | 增量代码生成工具 |
| `ProjectDomainScanTool` | `ddd.tools` | 项目扫描工具 |
| `DomainIndexingService` | `ddd.service` | 启动时索引服务 |
| `QdrantDomainKnowledgeStore` | `ddd.store` | 向量数据库实现 |
| `ProjectDomainScanner` | `ddd.scanner` | 静态代码扫描器 |
| `DomainSemanticAnalyzer` | `ddd.analyzer` | LLM 语义分析器 |

### B. 状态转换图

```
        用户输入需求
              ↓
        ┌─────────┐
        │ INITIAL │
        └────┬────┘
             │ startPhaseOne()
             ↓
    ┌────────────────────┐
    │ PHASE_ONE_DOMAIN   │
    │    _MODELING       │
    └─────────┬──────────┘
              │ completePhaseOneOutput()
              ↓
    ┌─────────────────────┐
    │ AWAITING_PHASE_ONE  │◄─┐
    │   _CONFIRMATION     │  │ 用户可以修改需求
    └──────────┬──────────┘  │ 重新生成模型
               │ confirmPhaseOne()
               │「模型已确认」
               ↓
    ┌─────────────────────┐
    │ PHASE_TWO_BUSINESS  │
    │       _FLOW         │
    └──────────┬──────────┘
               │ completePhaseTwoOutput()
               ↓
    ┌─────────────────────┐
    │ AWAITING_PHASE_TWO  │◄─┐
    │   _CONFIRMATION     │  │ 用户可以修改流程
    └──────────┬──────────┘  │ 重新梳理
               │ confirmPhaseTwo()
               │「流程已确认，开始生成代码」+ 现有代码
               ↓
    ┌─────────────────────┐
    │ PHASE_THREE_CODE    │
    │   _GENERATION       │
    └──────────┬──────────┘
               │ completePhaseThree()
               ↓
         ┌──────────┐
         │ COMPLETED│
         └──────────┘
```

### C. 数据流图

```
┌─────────────┐
│  用户需求    │
└──────┬──────┘
       │
       ↓
┌─────────────────────────────────────┐
│  阶段一：领域建模                    │
│  ┌───────────────────────────────┐  │
│  │ EnhancedRequirementAnalyzer   │  │
│  │   ↓                           │  │
│  │ ContextBoundaryAnalyzer       │  │
│  │   ↓                           │  │
│  │ DomainModelGenerator          │  │
│  └───────────┬───────────────────┘  │
└──────────────┼──────────────────────┘
               ↓
        ┌──────────────┐
        │  领域模型     │
        └──────┬───────┘
               │ 用户确认
               ↓
┌─────────────────────────────────────┐
│  阶段二：业务流程梳理                │
│  ┌───────────────────────────────┐  │
│  │ BusinessFlowAnalyzer          │  │
│  │   ↓                           │  │
│  │ StateMachineValidator (可选)  │  │
│  └───────────┬───────────────────┘  │
└──────────────┼──────────────────────┘
               ↓
        ┌──────────────┐
        │  业务流程     │
        └──────┬───────┘
               │ 用户确认 + 现有代码
               ↓
┌─────────────────────────────────────┐
│  阶段三：代码生成                    │
│  ┌───────────────────────────────┐  │
│  │ ProjectDomainScanTool (可选)  │  │
│  │   ↓                           │  │
│  │ IncrementalCodeGenerator      │  │
│  └───────────┬───────────────────┘  │
└──────────────┼──────────────────────┘
               ↓
      ┌─────────────────┐
      │  生成的代码      │
      │  - 新建文件      │
      │  - 修改建议      │
      │  - 集成说明      │
      └─────────────────┘

━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
       并行：知识库检索

┌──────────────────────────────────┐
│  DomainIndexingService           │
│  (应用启动时)                     │
│  ↓                               │
│  扫描现有项目                     │
│  ↓                               │
│  LLM 语义分析                     │
│  ↓                               │
│  写入 Qdrant 向量数据库           │
└─────────┬────────────────────────┘
          │
          ↓
┌────────────────────────────────────┐
│  QdrantDomainKnowledgeStore        │
│  - searchByRequirement()           │
│  - searchByDescription()           │
│  - findAllByProject()              │
└─────────┬──────────────────────────┘
          │
          └──► 阶段一、阶段三调用检索
                识别可复用组件
```

---

## 总结

DDD 扩展通过 **三阶段渐进式工作流** + **向量知识库** + **LLM 语义分析**，实现了从需求到代码的智能化转换。核心优势：

1. **严格的阶段分离**：避免过早陷入实现细节，确保领域模型的纯粹性
2. **用户参与决策**：每阶段需用户确认，避免生成不符合预期的代码
3. **增量建模支持**：自动识别现有组件，避免重复设计
4. **代码风格适配**：生成的代码匹配项目现有风格

适用场景：
- ✅ 微服务架构中的新服务开发
- ✅ 现有单体应用的 DDD 改造
- ✅ 快速验证领域模型设计
- ✅ 生成符合 DDD 规范的代码框架

---

**最后更新**：2026-02-01  
**作者**：Assistant Agent Team

# DDD 工作流可视化图表

本文档使用 Mermaid 语法绘制 DDD 扩展的核心流程图，可在支持 Mermaid 的环境中查看（如 GitHub、GitLab、Typora 等）。

---

## 1. 三阶段状态转换图

```mermaid
stateDiagram-v2
    [*] --> INITIAL: 应用启动
    
    INITIAL --> PHASE_ONE_DOMAIN_MODELING: 用户输入需求<br/>startPhaseOne()
    
    PHASE_ONE_DOMAIN_MODELING --> AWAITING_PHASE_ONE_CONFIRMATION: 完成领域建模<br/>completePhaseOneOutput()
    
    AWAITING_PHASE_ONE_CONFIRMATION --> PHASE_ONE_DOMAIN_MODELING: 用户要求修改模型
    
    AWAITING_PHASE_ONE_CONFIRMATION --> PHASE_TWO_BUSINESS_FLOW: 用户确认<br/>「模型已确认」<br/>confirmPhaseOne()
    
    PHASE_TWO_BUSINESS_FLOW --> AWAITING_PHASE_TWO_CONFIRMATION: 完成流程梳理<br/>completePhaseTwoOutput()
    
    AWAITING_PHASE_TWO_CONFIRMATION --> PHASE_TWO_BUSINESS_FLOW: 用户要求修改流程
    
    AWAITING_PHASE_TWO_CONFIRMATION --> PHASE_THREE_CODE_GENERATION: 用户确认<br/>「流程已确认，开始生成代码」<br/>+ 现有代码<br/>confirmPhaseTwo()
    
    PHASE_THREE_CODE_GENERATION --> COMPLETED: 完成代码生成<br/>completePhaseThree()
    
    COMPLETED --> [*]: 流程结束
    
    note right of INITIAL
        初始状态
        等待用户输入需求
    end note
    
    note right of AWAITING_PHASE_ONE_CONFIRMATION
        阶段一输出完成
        等待用户确认领域模型
    end note
    
    note right of AWAITING_PHASE_TWO_CONFIRMATION
        阶段二输出完成
        等待用户确认业务流程
    end note
```

---

## 2. 完整工作流序列图

```mermaid
sequenceDiagram
    actor User as 用户
    participant Hook as DDDPhaseControlHook
    participant Manager as DDDPhaseStateManager
    participant T1 as 阶段一工具
    participant T2 as 阶段二工具
    participant T3 as 阶段三工具
    participant Store as 知识库

    Note over User,Store: === 应用启动：索引现有项目 ===
    Store->>Store: DomainIndexingService<br/>扫描 + 分析 + 存储

    Note over User,Store: === 阶段一：领域建模 ===
    User->>Hook: 输入需求描述
    Hook->>Manager: 检测首次输入，启动阶段一
    Manager->>Manager: setCurrentPhase(PHASE_ONE)
    Hook->>T1: 调用 EnhancedRequirementAnalyzerTool
    T1->>Store: 检索现有组件
    Store-->>T1: 返回相似组件
    T1-->>User: 输出需求拆解结果 + 复用建议
    
    T1->>T1: ContextBoundaryAnalyzerTool<br/>上下文边界分析
    T1-->>User: 输出边界分析结果
    
    T1->>T1: DomainModelGeneratorTool<br/>生成领域模型
    T1->>Manager: completePhaseOneOutput(model)
    Manager->>Manager: setCurrentPhase(AWAITING_PHASE_ONE)
    T1-->>User: 📋 输出领域模型<br/>提示：「模型已确认」进入阶段二

    Note over User,Store: === 用户确认 ===
    User->>Hook: 「模型已确认」
    Hook->>Manager: confirmPhaseOne()
    Manager->>Manager: setCurrentPhase(PHASE_TWO)

    Note over User,Store: === 阶段二：业务流程梳理 ===
    Hook->>T2: 调用 BusinessFlowAnalyzerTool
    T2->>T2: 基于领域模型梳理业务流程
    T2->>Manager: completePhaseTwoOutput(flows)
    Manager->>Manager: setCurrentPhase(AWAITING_PHASE_TWO)
    T2-->>User: 📋 输出业务流程<br/>提示：「流程已确认，开始生成代码」

    Note over User,Store: === 用户确认 + 提供代码 ===
    User->>Hook: 「流程已确认，开始生成代码」<br/>+ 现有代码片段
    Hook->>Manager: confirmPhaseTwo(existingCode)
    Manager->>Manager: setCurrentPhase(PHASE_THREE)

    Note over User,Store: === 阶段三：代码生成 ===
    Hook->>T3: 调用 IncrementalCodeGeneratorTool
    T3->>Store: 查询现有组件
    Store-->>T3: 返回组件清单
    T3->>T3: 分析现有代码风格
    T3->>T3: 区分新建 vs 修改
    T3->>T3: 生成代码
    T3->>Manager: completePhaseThree(code)
    Manager->>Manager: setCurrentPhase(COMPLETED)
    T3-->>User: 📦 输出生成结果<br/>- 新建文件<br/>- 修改建议<br/>- 集成说明

    Note over User,Store: === 流程完成 ===
```

---

## 3. 阶段一详细流程图

```mermaid
flowchart TD
    Start([用户输入需求]) --> Hook[DDDPhaseControlHook 拦截]
    Hook --> CheckPhase{当前阶段?}
    CheckPhase -->|INITIAL| StartP1[startPhaseOne]
    StartP1 --> T1_1[EnhancedRequirementAnalyzerTool]
    
    T1_1 --> Extract[提取领域概念]
    Extract --> Actors[识别参与者]
    Extract --> Scenarios[提取业务场景]
    Extract --> Nouns[提取名词<br/>实体候选]
    Extract --> Verbs[提取动词<br/>行为候选]
    Extract --> Rules[提取业务规则]
    
    Nouns --> Search{指定了<br/>project_id?}
    Search -->|是| VectorSearch[向量检索相似组件]
    VectorSearch --> CalcScore[计算相似度]
    CalcScore --> GenSuggestion[生成复用建议]
    GenSuggestion --> Output1[输出需求拆解结果]
    Search -->|否| Output1
    
    Output1 --> T1_2[ContextBoundaryAnalyzerTool]
    T1_2 --> IdentifyBC[识别限界上下文]
    IdentifyBC --> SuggestAgg[建议聚合划分]
    SuggestAgg --> AnalyzeRel[分析上下文关系]
    AnalyzeRel --> Output2[输出边界分析结果]
    
    Output2 --> T1_3[DomainModelGeneratorTool]
    T1_3 --> GenSubDomain[生成子域定义]
    GenSubDomain --> GenBC[生成限界上下文]
    GenBC --> GenAgg[生成聚合结构<br/>- 聚合根<br/>- 实体<br/>- 值对象]
    GenAgg --> GenEvent[生成领域事件]
    GenEvent --> GenService[生成领域服务]
    GenService --> GenMapping[生成上下文映射]
    GenMapping --> FormatOutput[格式化输出]
    
    FormatOutput --> Complete[completePhaseOneOutput]
    Complete --> SetState[setCurrentPhase<br/>AWAITING_PHASE_ONE]
    SetState --> WaitConfirm[等待用户确认]
    
    WaitConfirm --> End([输出领域模型])
    
    style Start fill:#e1f5e1
    style End fill:#ffe1e1
    style T1_1 fill:#e3f2fd
    style T1_2 fill:#e3f2fd
    style T1_3 fill:#e3f2fd
```

---

## 4. 知识库索引流程图

```mermaid
flowchart TD
    Start([应用启动]) --> CheckConfig{配置了<br/>indexing.enabled?}
    CheckConfig -->|否| Skip([跳过索引])
    CheckConfig -->|是| Delay[延迟 startup-delay ms]
    
    Delay --> ReadConfig[读取 projects 配置]
    ReadConfig --> LoopStart{遍历项目}
    
    LoopStart --> Project[获取项目配置]
    Project --> Scanner[ProjectDomainScanner<br/>静态扫描]
    
    Scanner --> ScanFiles[扫描 .java 文件]
    ScanFiles --> DetectType[识别组件类型]
    
    DetectType --> CheckAnnotation{检查注解?}
    CheckAnnotation -->|@AggregateRoot| TypeAgg[标记为聚合根]
    CheckAnnotation -->|@Entity| TypeEntity[标记为实体]
    CheckAnnotation -->|@Embeddable| TypeVO[标记为值对象]
    CheckAnnotation -->|其他| CheckName[检查类名约定]
    
    CheckName -->|*Repository| TypeRepo[标记为仓库]
    CheckName -->|*Event| TypeEvent[标记为领域事件]
    CheckName -->|*DomainService| TypeService[标记为领域服务]
    
    TypeAgg --> Collect[收集到扫描结果]
    TypeEntity --> Collect
    TypeVO --> Collect
    TypeRepo --> Collect
    TypeEvent --> Collect
    TypeService --> Collect
    
    Collect --> BatchCheck{收集满<br/>batch-size?}
    BatchCheck -->|否| LoopStart
    BatchCheck -->|是| Analyze[DomainSemanticAnalyzer<br/>批量LLM分析]
    
    Analyze --> CallLLM[调用 ChatModel]
    CallLLM --> ParseJSON[解析 JSON 结果]
    ParseJSON --> BuildSemantics[构建 DomainComponentSemantics]
    
    BuildSemantics --> Embed[EmbeddingModel<br/>生成向量]
    Embed --> Store[(存入 Qdrant)]
    
    Store --> LoopStart
    
    LoopStart -->|完成| Summary[输出索引统计]
    Summary --> FileWatch{配置了<br/>file-watch?}
    FileWatch -->|是| StartWatch[启动文件监听]
    FileWatch -->|否| End([索引完成])
    StartWatch --> End
    
    style Start fill:#e1f5e1
    style End fill:#ffe1e1
    style Scanner fill:#fff3e0
    style Analyze fill:#f3e5f5
    style Store fill:#e0f2f1
```

---

## 5. 增量代码生成决策树

```mermaid
flowchart TD
    Start([阶段三开始]) --> Input[获取输入<br/>- 领域模型<br/>- 业务流程<br/>- project_id<br/>- 现有代码]
    
    Input --> QueryStore[查询向量数据库<br/>获取现有组件]
    QueryStore --> ExtractStyle[提取代码风格<br/>- Lombok?<br/>- JPA?<br/>- 包结构]
    
    ExtractStyle --> LoopModel{遍历领域模型<br/>中的组件}
    
    LoopModel --> GetComponent[获取组件定义]
    GetComponent --> CheckExist{现有组件中<br/>存在同名类?}
    
    CheckExist -->|是| ExistingComp[识别为现有组件]
    ExistingComp --> AnalyzeChange[分析需要的修改]
    
    AnalyzeChange --> CheckProps{需要添加<br/>新属性?}
    CheckProps -->|是| GenAddField[生成 ADD_FIELD 修改]
    CheckProps -->|否| CheckMethods{需要添加<br/>新方法?}
    
    CheckMethods -->|是| GenAddMethod[生成 ADD_METHOD 修改]
    CheckMethods -->|否| GenExtend[生成 EXTEND 建议]
    
    GenAddField --> AddToModified[添加到 modified_files]
    GenAddMethod --> AddToModified
    GenExtend --> AddToModified
    
    CheckExist -->|否| NewComp[识别为新组件]
    NewComp --> GenCode[生成完整代码]
    
    GenCode --> CheckType{组件类型?}
    CheckType -->|聚合根| GenAggCode[生成聚合根代码<br/>- @Entity<br/>- ID字段<br/>- 状态字段<br/>- 创建方法]
    CheckType -->|实体| GenEntityCode[生成实体代码<br/>- @Entity<br/>- ID字段]
    CheckType -->|值对象| GenVOCode[生成值对象代码<br/>- @Embeddable<br/>- final class<br/>- equals/hashCode]
    CheckType -->|领域事件| GenEventCode[生成事件代码<br/>- 事件字段<br/>- 构造方法]
    CheckType -->|领域服务| GenServiceCode[生成服务代码<br/>- @Service]
    
    GenAggCode --> ApplyStyle{使用 Lombok?}
    GenEntityCode --> ApplyStyle
    GenVOCode --> ApplyStyle
    GenEventCode --> ApplyStyle
    GenServiceCode --> ApplyStyle
    
    ApplyStyle -->|是| AddLombok[添加 Lombok 注解<br/>@Getter, @Setter等]
    ApplyStyle -->|否| GenGetterSetter[生成 getter/setter]
    
    AddLombok --> AddToNew[添加到 new_files]
    GenGetterSetter --> AddToNew
    
    AddToNew --> CheckRepo{是聚合根?}
    CheckRepo -->|是| GenRepo[同时生成<br/>Repository 接口]
    CheckRepo -->|否| LoopModel
    GenRepo --> AddToNew
    
    AddToModified --> LoopModel
    
    LoopModel -->|完成| GenIntegration[生成集成说明]
    GenIntegration --> GenRisk[生成风险提示]
    GenRisk --> FormatOutput[格式化输出]
    
    FormatOutput --> End([返回生成结果])
    
    style Start fill:#e1f5e1
    style End fill:#ffe1e1
    style CheckExist fill:#fff9c4
    style GenCode fill:#e1bee7
    style AddToNew fill:#c8e6c9
    style AddToModified fill:#ffccbc
```

---

## 6. 组件架构图

```mermaid
graph TB
    subgraph User["用户层"]
        U1[用户输入需求]
        U2[用户确认指令]
        U3[用户查看输出]
    end
    
    subgraph Control["控制层"]
        Hook[DDDPhaseControlHook<br/>阶段拦截器]
        Manager[DDDPhaseStateManager<br/>状态管理器]
        Interceptor[DDDToolContextInterceptor<br/>工具拦截器]
    end
    
    subgraph Tools["工具层"]
        subgraph P1["阶段一工具"]
            T1_1[EnhancedRequirementAnalyzerTool<br/>需求拆解]
            T1_2[ContextBoundaryAnalyzerTool<br/>边界分析]
            T1_3[DomainModelGeneratorTool<br/>模型生成]
        end
        
        subgraph P2["阶段二工具"]
            T2_1[BusinessFlowAnalyzerTool<br/>流程梳理]
            T2_2[StateMachineValidatorTool<br/>状态验证]
        end
        
        subgraph P3["阶段三工具"]
            T3_1[ProjectDomainScanTool<br/>项目扫描]
            T3_2[IncrementalCodeGeneratorTool<br/>代码生成]
        end
        
        subgraph Aux["辅助工具"]
            T4_1[DomainKnowledgeSearchTool<br/>知识检索]
            T4_2[LLMCodebaseScannerTool<br/>代码库扫描]
        end
    end
    
    subgraph Knowledge["知识库层"]
        Store[DomainKnowledgeStore<br/>知识库接口]
        Qdrant[(QdrantDomainKnowledgeStore<br/>Qdrant实现)]
        Indexer[DomainIndexingService<br/>启动时索引]
    end
    
    subgraph Analysis["扫描分析层"]
        Scanner[ProjectDomainScanner<br/>静态扫描器]
        Analyzer[DomainSemanticAnalyzer<br/>语义分析器]
    end
    
    subgraph External["外部依赖"]
        LLM[ChatModel<br/>大语言模型]
        Embed[EmbeddingModel<br/>向量模型]
        Vector[(Qdrant<br/>向量数据库)]
    end
    
    U1 --> Hook
    U2 --> Hook
    Hook --> Manager
    Hook --> T1_1
    Hook --> T2_1
    Hook --> T3_2
    
    Manager --> Hook
    
    T1_1 --> T1_2
    T1_2 --> T1_3
    T1_3 --> Manager
    
    T2_1 --> T2_2
    T2_2 --> Manager
    
    T3_1 --> T3_2
    T3_2 --> Manager
    
    T1_1 --> Store
    T3_2 --> Store
    T4_1 --> Store
    
    Store --> Qdrant
    Qdrant --> Vector
    
    Indexer --> Scanner
    Scanner --> Analyzer
    Analyzer --> LLM
    Analyzer --> Store
    Store --> Embed
    
    T3_1 --> Scanner
    T3_1 --> Analyzer
    
    Manager --> U3
    T1_3 --> U3
    T2_1 --> U3
    T3_2 --> U3
    
    style User fill:#e8f5e9
    style Control fill:#fff3e0
    style Tools fill:#e3f2fd
    style Knowledge fill:#f3e5f5
    style Analysis fill:#fce4ec
    style External fill:#eceff1
```

---

## 7. 阶段与工具映射关系

```mermaid
graph LR
    subgraph Phases["阶段"]
        P1[阶段一<br/>DOMAIN_MODELING]
        P2[阶段二<br/>BUSINESS_FLOW]
        P3[阶段三<br/>CODE_GENERATION]
    end
    
    subgraph Tools["工具"]
        T1[EnhancedRequirementAnalyzerTool]
        T2[ContextBoundaryAnalyzerTool]
        T3[DomainModelGeneratorTool]
        T4[BusinessFlowAnalyzerTool]
        T5[StateMachineValidatorTool]
        T6[ProjectDomainScanTool]
        T7[IncrementalCodeGeneratorTool]
        T8[DomainKnowledgeSearchTool<br/>任何阶段可用]
    end
    
    P1 --> T1
    P1 --> T2
    P1 --> T3
    
    P2 --> T4
    P2 --> T5
    
    P3 --> T6
    P3 --> T7
    
    P1 -.-> T8
    P2 -.-> T8
    P3 -.-> T8
    
    style P1 fill:#e3f2fd
    style P2 fill:#f3e5f5
    style P3 fill:#e8f5e9
    style T8 fill:#fff3e0
```

---

## 8. 数据流图

```mermaid
flowchart LR
    subgraph Input["输入"]
        I1[原始需求]
        I2[现有代码]
        I3[项目ID]
    end
    
    subgraph Phase1["阶段一：领域建模"]
        P1_1[需求拆解]
        P1_2[边界分析]
        P1_3[模型生成]
        
        P1_1 --> P1_2
        P1_2 --> P1_3
    end
    
    subgraph Output1["输出一"]
        O1[领域模型<br/>- 子域<br/>- 限界上下文<br/>- 聚合]
    end
    
    subgraph Phase2["阶段二：业务流程"]
        P2_1[流程梳理]
        P2_2[状态验证]
        
        P2_1 --> P2_2
    end
    
    subgraph Output2["输出二"]
        O2[业务流程<br/>- 主成功路径<br/>- 异常路径<br/>- 状态变迁]
    end
    
    subgraph Phase3["阶段三：代码生成"]
        P3_1[项目扫描]
        P3_2[匹配现有组件]
        P3_3[生成代码]
        
        P3_1 --> P3_2
        P3_2 --> P3_3
    end
    
    subgraph Output3["输出三"]
        O3[生成结果<br/>- 新建文件<br/>- 修改建议<br/>- 集成说明]
    end
    
    subgraph KB["知识库"]
        KB1[(向量数据库<br/>现有组件)]
    end
    
    I1 --> P1_1
    I3 --> KB1
    KB1 -.检索相似组件.-> P1_1
    P1_3 --> O1
    
    O1 --> |用户确认| P2_1
    I1 --> P2_1
    P2_2 --> O2
    
    O2 --> |用户确认| P3_1
    O1 --> P3_3
    I2 --> P3_1
    I3 --> P3_2
    KB1 -.查询现有组件.-> P3_2
    P3_3 --> O3
    
    style Input fill:#e1f5e1
    style Output1 fill:#fff3e0
    style Output2 fill:#fff3e0
    style Output3 fill:#fff3e0
    style KB fill:#f3e5f5
    style Phase1 fill:#e3f2fd
    style Phase2 fill:#e3f2fd
    style Phase3 fill:#e3f2fd
```

---

## 9. 复用策略决策树

```mermaid
graph TD
    Start([检索到相似组件]) --> CalcSim[计算相似度<br/>使用向量余弦相似度]
    
    CalcSim --> Check1{相似度 >= 0.8?}
    Check1 -->|是| High[高度相似]
    Check1 -->|否| Check2{相似度 >= 0.6?}
    
    Check2 -->|是| Medium[中度相似]
    Check2 -->|否| Low[低度相似]
    
    High --> Action1[🟢 建议：直接复用<br/>- 不生成新文件<br/>- 在现有组件上扩展]
    Medium --> Action2[🟡 建议：扩展复用<br/>- 可能需要修改现有组件<br/>- 添加新字段/方法]
    Low --> Action3[🔴 建议：新建组件<br/>- 创建新文件<br/>- 独立实现]
    
    Action1 --> Output[返回建议给用户]
    Action2 --> Output
    Action3 --> Output
    
    Output --> UserDecision{用户决策}
    UserDecision -->|采纳建议| Adopt[按建议执行]
    UserDecision -->|忽略建议| Ignore[按原计划执行]
    
    style High fill:#c8e6c9
    style Medium fill:#fff9c4
    style Low fill:#ffccbc
    style Action1 fill:#a5d6a7
    style Action2 fill:#fff59d
    style Action3 fill:#ffab91
```

---

## 使用说明

### 在 GitHub/GitLab 上查看

这些图表在 GitHub、GitLab 等平台的 Markdown 渲染器中可以直接显示。

### 在本地编辑器中查看

推荐使用以下工具：

1. **Typora**：支持实时预览 Mermaid 图表
2. **VS Code** + Markdown Preview Mermaid Support 插件
3. **Obsidian**：内置 Mermaid 支持
4. **在线编辑器**：https://mermaid.live/

### 导出为图片

使用 Mermaid CLI：

```bash
# 安装 mermaid-cli
npm install -g @mermaid-js/mermaid-cli

# 导出为 PNG
mmdc -i ddd-workflow-diagrams.md -o output.png

# 导出为 SVG
mmdc -i ddd-workflow-diagrams.md -o output.svg
```

---

**最后更新**：2026-02-01  
**Mermaid 版本**：10.x

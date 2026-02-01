# 文件监听与增量索引功能说明

## 概述

该功能为 DDD 扩展模块提供了智能的文件监听和增量索引能力，通过 MD5 校验机制实现高效的代码变更检测和自动重新分析。

## 核心特性

### 1. 增量索引（Incremental Indexing）

**问题背景：**
- 项目启动时全量分析所有代码耗时长
- 大部分文件的改动频率很低
- 重复分析未变更的文件浪费资源

**解决方案：**
- 为每个文件保存 MD5 哈希值
- 启动时只分析 MD5 值发生变化的文件
- MD5 值存储在 Qdrant 向量数据库的 metadata 中

**工作流程：**
```
1. 扫描项目中的所有 Java 文件
2. 计算每个文件的 MD5 哈希值
3. 与数据库中存储的 MD5 值比对
4. 只对 MD5 值不同的文件进行 LLM 分析
5. 更新向量数据库和 MD5 索引
```

### 2. 文件监听（File Watching）

**问题背景：**
- 开发过程中代码频繁变更
- 手动触发重新分析效率低
- 需要实时更新领域知识库

**解决方案：**
- 使用 Java NIO `WatchService` 监听项目目录
- 自动检测文件的创建、修改、删除事件
- 批量处理变更，避免频繁触发分析

**工作流程：**
```
1. 启动时注册项目目录的文件监听
2. 监听线程持续监控文件系统事件
3. 将变更的文件路径加入队列（去重）
4. 定时批量处理队列中的文件
5. 对变更文件进行 MD5 校验和 LLM 分析
6. 删除事件会从向量数据库中移除对应记录
```

### 3. MD5 校验机制

**MD5 计算：**
```java
private String calculateSourceHash(String sourceCode) {
    MessageDigest md = MessageDigest.getInstance("MD5");
    byte[] digest = md.digest(sourceCode.getBytes());
    // 转换为十六进制字符串
    return toHexString(digest);
}
```

**存储位置：**
- Qdrant 向量数据库的 `sourceCodeHash` 字段
- 本地内存缓存（快速查找）

**比对逻辑：**
```java
boolean needsUpdate = !Objects.equals(existingHash, currentHash);
```

## 配置说明

### 基本配置

```yaml
spring:
  ai:
    alibaba:
      codeact:
        extension:
          ddd:
            llm-scanner:
              # 启用启动时自动索引
              auto-index-on-startup: true
              
              # 项目路径
              index-project-path: /path/to/your/project
              
              # 启用增量索引
              incremental-index: true
              
              # 启用文件监听
              auto-watch: true
              
              # 文件变更检测间隔（秒）
              watch-interval-seconds: 30
```

### 配置参数详解

| 参数 | 类型 | 默认值 | 说明 |
|------|------|--------|------|
| `auto-index-on-startup` | boolean | false | 启动时是否自动索引项目代码 |
| `index-project-path` | String | null | 要索引的项目路径（绝对路径） |
| `incremental-index` | boolean | true | 是否启用增量索引（只分析变更文件） |
| `auto-watch` | boolean | false | 是否启用文件监听（自动监听目录变更） |
| `watch-interval-seconds` | int | 30 | 文件变更检测间隔（批量处理周期） |

## 使用场景

### 场景 1：大型项目启动优化

**问题：**
- 项目有 1000+ 个 Java 类
- 全量分析需要 30+ 分钟
- 每次启动都要等待很长时间

**方案：**
```yaml
llm-scanner:
  auto-index-on-startup: true
  incremental-index: true
  auto-watch: false  # 启动阶段不启用监听
```

**效果：**
- 首次启动：全量分析所有文件
- 后续启动：只分析变更的文件（通常 < 1 分钟）

### 场景 2：开发过程实时更新

**问题：**
- 开发过程中频繁修改代码
- 需要实时更新领域知识库
- 手动触发重新分析太麻烦

**方案：**
```yaml
llm-scanner:
  auto-index-on-startup: true
  incremental-index: true
  auto-watch: true
  watch-interval-seconds: 60  # 每分钟处理一次变更
```

**效果：**
- 自动监听代码变更
- 批量处理变更文件
- 无需手动干预

### 场景 3：CI/CD 环境

**问题：**
- 每次构建都需要分析代码
- 构建环境资源有限
- 需要快速完成分析

**方案：**
```yaml
llm-scanner:
  auto-index-on-startup: true
  incremental-index: true
  auto-watch: false  # CI环境不需要监听
  max-code-length: 6000  # 限制代码长度节省资源
```

**效果：**
- 快速增量分析
- 节省构建时间
- 降低资源消耗

## 技术实现

### 1. 文件监听器架构

```
┌─────────────────────────────────────────────────────────────┐
│                    DomainIndexingService                     │
├─────────────────────────────────────────────────────────────┤
│                                                               │
│  ┌────────────────┐    ┌────────────────┐                   │
│  │  WatchService  │───▶│  Watch Thread  │                   │
│  │  (Java NIO)    │    │  (监听文件事件) │                   │
│  └────────────────┘    └────────────────┘                   │
│           │                      │                           │
│           ▼                      ▼                           │
│  ┌──────────────────────────────────────┐                   │
│  │      Changed Files Queue              │                   │
│  │      (ConcurrentHashMap.newKeySet)   │                   │
│  └──────────────────────────────────────┘                   │
│           │                                                   │
│           ▼                                                   │
│  ┌──────────────────────────────────────┐                   │
│  │  ScheduledExecutorService            │                   │
│  │  (定时批量处理)                        │                   │
│  └──────────────────────────────────────┘                   │
│           │                                                   │
│           ▼                                                   │
│  ┌──────────────────────────────────────┐                   │
│  │  processChangedFiles()               │                   │
│  │  - MD5校验                            │                   │
│  │  - LLM分析                            │                   │
│  │  - 更新向量数据库                      │                   │
│  └──────────────────────────────────────┘                   │
└─────────────────────────────────────────────────────────────┘
```

### 2. 关键方法说明

#### startWatching()
```java
public void startWatching(Path projectPath, String projectId, 
                         DDDExtensionProperties.LLMScannerConfig config)
```
- 初始化 `WatchService`
- 递归注册所有子目录
- 启动监听线程
- 启动定时处理任务

#### watchForChanges()
```java
private void watchForChanges(DDDExtensionProperties.LLMScannerConfig config)
```
- 持续轮询文件系统事件
- 识别 Java 文件的变更
- 将变更文件加入队列
- 处理文件删除事件

#### processChangedFiles()
```java
private void processChangedFiles(DDDExtensionProperties.LLMScannerConfig config)
```
- 批量获取队列中的文件
- MD5 校验判断是否需要重新分析
- 调用 LLM 进行语义分析
- 更新向量数据库

#### scanSingleFile()
```java
private ScannedDomainComponent scanSingleFile(Path filePath, String sourceCode)
```
- 解析单个 Java 文件
- 提取类名、包名等信息
- 推断组件类型
- 创建 `ScannedDomainComponent` 对象

### 3. 目录过滤规则

默认排除的目录：
- `target` - Maven 构建输出
- `build` - Gradle 构建输出
- `.git` - Git 版本控制
- `.idea` - IntelliJ IDEA 配置
- `node_modules` - Node.js 依赖
- 所有以 `.` 开头的隐藏目录

### 4. 事件处理

支持的文件事件：
- `ENTRY_CREATE` - 文件创建
- `ENTRY_MODIFY` - 文件修改
- `ENTRY_DELETE` - 文件删除

对于创建和修改事件：
1. 将文件路径加入队列
2. 等待批量处理周期
3. 进行 MD5 校验和分析

对于删除事件：
1. 立即从向量数据库删除
2. 清理相关索引

## 性能优化

### 1. 批量处理

- 避免每次文件变更都触发分析
- 通过 `watch-interval-seconds` 配置批量处理周期
- 减少 LLM API 调用频率

### 2. 去重机制

- 使用 `ConcurrentHashMap.newKeySet()` 存储变更文件
- 自动去重相同文件的多次变更事件
- 避免重复分析

### 3. 单线程分析

- LLM 分析使用单线程执行器
- 避免并发请求过多
- 控制资源消耗

### 4. 本地索引缓存

- 内存中缓存 className、FQN、sourceHash
- 快速判断是否需要更新
- 减少向量数据库查询

## 监控与日志

### 日志级别

- `INFO` - 关键操作（启动监听、处理文件、更新索引）
- `DEBUG` - 详细信息（注册目录、文件变更事件）
- `WARN` - 警告（文件不存在、解析失败）
- `ERROR` - 错误（监听失败、分析失败）

### 关键日志示例

启动监听：
```
INFO  DomainIndexingService#startWatching 文件监听已启动，监听路径: /path/to/project
```

检测变更：
```
INFO  DomainIndexingService#watchForChanges 文件变更: /path/to/file.java (ENTRY_MODIFY)
```

处理变更：
```
INFO  DomainIndexingService#processChangedFiles 开始处理 5 个变更文件
INFO  DomainIndexingService#processChangedFiles 文件需要重新分析: UserEntity (MD5变更)
INFO  DomainIndexingService#processChangedFiles 成功更新 5 个组件的索引
```

## 注意事项

### 1. 资源消耗

- 文件监听会占用少量系统资源
- LLM 分析会消耗 API 配额
- 建议根据实际情况调整 `watch-interval-seconds`

### 2. 大型项目

- 建议首次全量分析在非高峰期进行
- 可以通过 `include-packages` 和 `exclude-packages` 过滤包
- 使用 `max-code-length` 限制代码长度

### 3. 分布式环境

- 当前实现不支持分布式文件监听
- 多实例启动会导致重复分析
- 建议只在一个实例上启用 `auto-watch`

### 4. 文件系统兼容性

- 使用 Java NIO WatchService（跨平台）
- Linux：基于 inotify
- macOS：基于 FSEvents
- Windows：基于 NTFS Change Journal

## 故障排查

### 问题 1：监听未生效

**症状：** 文件变更后没有自动重新分析

**排查步骤：**
1. 检查配置 `auto-watch: true`
2. 查看日志是否有 "文件监听已启动"
3. 确认文件路径在监听范围内
4. 检查 `watch-interval-seconds` 是否过长

### 问题 2：重复分析

**症状：** 同一个文件被多次分析

**排查步骤：**
1. 检查 MD5 校验是否正常
2. 查看数据库中的 `sourceCodeHash` 字段
3. 确认没有多个实例同时监听

### 问题 3：删除事件未处理

**症状：** 删除文件后向量数据库中仍有记录

**排查步骤：**
1. 检查日志中的删除事件
2. 确认 `deleteByFilePath` 方法是否执行
3. 查看 Qdrant 数据库中的数据

## 未来改进

### 1. 分布式支持

- 使用分布式锁避免重复分析
- Redis 或 ZooKeeper 协调多实例

### 2. 增量 Embedding

- 只对变更部分重新生成 Embedding
- 减少 Embedding API 调用

### 3. 智能批处理

- 根据文件大小和变更频率动态调整批处理策略
- 优先处理核心领域模型

### 4. 变更历史

- 记录文件的变更历史
- 支持回滚到历史版本

## 参考资料

- [Java NIO WatchService](https://docs.oracle.com/javase/tutorial/essential/io/notification.html)
- [Qdrant Vector Database](https://qdrant.tech/)
- [MD5 Hash Algorithm](https://en.wikipedia.org/wiki/MD5)

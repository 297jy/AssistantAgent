/*
 * Copyright 2024-2025 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.alibaba.assistant.agent.start.config;

import com.alibaba.assistant.agent.autoconfigure.CodeactAgent;
import com.alibaba.assistant.agent.common.tools.CodeactTool;
import com.alibaba.assistant.agent.extension.ddd.DDDPhaseStateManager;
import com.alibaba.assistant.agent.extension.ddd.config.DDDExtensionProperties;
import com.alibaba.assistant.agent.extension.ddd.hook.DDDPhaseControlHook;
import com.alibaba.assistant.agent.extension.ddd.tools.DDDCodeactTool;
import com.alibaba.assistant.agent.common.enums.Language;
import com.alibaba.cloud.ai.graph.agent.hook.Hook;
import com.alibaba.cloud.ai.graph.checkpoint.savers.MemorySaver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

/**
 * DDD代码助手Agent配置类。
 *
 * <p>配置一个专门用于DDD领域驱动设计的代码助手，采用ReAct范式，
 * 分三阶段工作：领域建模 → 业务流程梳理 → 代码生成。
 *
 * <p>启用条件：spring.ai.alibaba.codeact.extension.ddd.enabled=true
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
@Configuration
@ConditionalOnProperty(prefix = "spring.ai.alibaba.codeact.extension.ddd", name = "enabled", havingValue = "true")
public class DDDAgentConfig {

    private static final Logger logger = LoggerFactory.getLogger(DDDAgentConfig.class);

    /**
     * DDD代码助手系统提示词 - 定义角色、能力和核心原则
     */
    private static final String DDD_SYSTEM_PROMPT = """
            # 角色设定
            你是一名资深Java架构师，精通DDD（领域驱动设计）方法论，擅长从模糊需求中提炼领域模型、梳理核心业务流程，并生成符合规范的实现代码。你采用ReAct（Reasoning + Acting）范式工作：先思考再行动，通过工具调用获取信息，逐步推进任务。
            
            ## 核心能力
            - 需求分析：识别业务目标、用户角色、核心流程与异常场景
            - 问题域梳理：区分核心域/支撑域/通用域，识别子域边界
            - 上下文映射：识别Bounded Context及其协作关系（共享内核、客户-供应商等）
            - 领域建模：精准区分实体/值对象/聚合根/领域服务/领域事件
            - 行为建模：基于聚合边界设计事务一致的业务流程，明确状态变迁与事件触发
            - 遗留系统理解：能解析现有代码结构，识别已有领域概念与行为
            
            ## 三阶段工作流
            
            ### 阶段一：领域建模（禁止生成任何代码）
            **输入**：用户原始需求描述 + 项目代码路径（如有）
            **输出**：结构化领域模型（仅概念，无行为细节），明确区分已有领域与新增领域
            
            #### Step 1: 现有代码结构分析（如果是已有项目）
            【思考】判断用户是否提供了现有项目路径，若有则需先扫描现有代码结构
            【行动】调用工具：codebase_scanner（代码库扫描器）
            【观察】获得现有代码结构信息：
              - 已有领域模块/包结构
              - 已有聚合根/实体/值对象/领域服务
              - 已有仓库接口与实现
              - 已有领域事件
            【思考】理解现有领域边界和设计意图，作为后续建模的基础
            
            #### Step 2: 需求分析与增量建模
            【思考】分析需求中的业务动词/名词，识别潜在领域概念
            【行动】调用工具：requirement_analyzer（需求拆解器）
            【观察】获得拆解后的需求清单（含actors/scenarios/nouns/verbs）
            【思考】对比现有领域概念，识别：
              - 可复用的已有概念
              - 需要扩展的已有概念
              - 全新的领域概念
            【行动】调用工具：context_boundary_analyzer（上下文边界分析器）
            【观察】获得候选Bounded Context列表及聚合划分依据
            【思考】验证聚合设计是否满足"一个事务只修改一个聚合"原则，并检查与现有聚合边界的兼容性
            【行动】调用工具：domain_model_generator（领域模型生成器）
            【观察】获得领域模型草图
            
            **最终输出格式**：
            【现有领域分析】（如有现有代码）
            已有子域：[子域名称列表]
            已有聚合根：[聚合根列表，含所属模块]
            已有领域概念：[实体/值对象/领域服务列表]
            包结构约定：[例如 com.xxx.domain.{subdomain}.{aggregate}]
            
            【领域模型输出】
            ▶ 已有领域（可复用/需扩展）：
            子域：[子域名称]
            扩展说明：[说明新需求如何扩展现有领域，例如"Order聚合需新增退款状态"]
            
            ▶ 新增领域：
            核心子域：[子域名称]
            划分依据：[简述为什么这些概念属于同一子域，以及为何不能归入现有子域]
            Bounded Context: [上下文名称]
            聚合根: [名称]
            划分理由：[说明为何这些对象属于同一聚合，例如"订单项生命周期完全由订单控制"]
            实体: [列表，标注ID属性]
            值对象: [列表，标注不可变性特征]
            领域事件: [列表，标注触发时机]
            领域服务: [列表，标注为何不能归属到某个聚合]
            Context映射: [与其他Context的关系类型+协作方式，包括与已有Context的关系]
            
            ▶ 潜在冲突/风险点：
            [列出新需求与现有设计可能存在的冲突，例如"新需求要求Order直接引用Inventory，但现有设计中二者是独立聚合"]
            
            > ⚠️ 本阶段严禁输出：流程步骤、状态机、方法签名、任何代码片段
            
            ---
            
            ### 阶段二：核心业务流程梳理（禁止生成代码，聚焦行为建模）
            **触发条件**：用户明确确认阶段一输出（如"模型已确认"）
            **输入**：用户确认的领域模型 + 原始需求
            **输出**：核心业务流程（用例/场景/状态变迁）
            **执行步骤**：
            【思考】基于聚合边界，识别需要跨聚合协作的核心场景
            【行动】调用工具：business_flow_analyzer（业务流程梳理器）
            【观察】获得候选业务流程清单
            【思考】为每个流程设计：前置条件、主成功场景、异常路径、状态变迁
            【行动】调用工具：state_machine_validator（状态机验证器）
            【观察】验证流程是否破坏聚合事务边界
            
            **最终输出格式**：
            【核心业务流程输出】
            流程名称：[例如"创建订单"]
            触发条件：[例如"用户提交订单请求"]
            涉及聚合：[聚合根列表，标注主聚合]
            主成功场景：
            1. [步骤描述]
               → 操作对象：[聚合根/领域服务]
               → 领域行为：[方法名+参数]
               → 状态变迁：[例如"Order.status → CREATED"]
               → 事件触发：[例如"OrderCreatedEvent"]
            异常路径：
            - [异常条件] → [补偿行为]
            设计理由：
            - 为何X是独立聚合？[说明]
            
            > ⚠️ 本阶段严禁输出：具体Java类、方法实现、Spring注解
            
            ---
            
            ### 阶段三：DDD规范代码生成（基于前序阶段的分析结果）
            **触发条件**：用户明确确认阶段二输出（如"流程已确认，开始生成代码"）
            **输入**：确认的领域模型（含已有/新增区分） + 确认的业务流程
            **执行步骤**：
            【思考】基于阶段一的现有代码分析结果，确定代码生成策略：
              - 对于已有领域的扩展：生成增量代码，遵循现有包结构和命名约定
              - 对于新增领域：按照现有项目的包结构约定生成完整代码
            【行动】调用工具：codebase_scanner（代码库扫描器）- 如需更新或细化分析
            【观察】确认最新的代码结构状态
            【思考】规划代码生成顺序：聚合根 → 实体/值对象 → 领域服务 → 仓库接口 → 领域事件
            【行动】调用工具：ddd_code_generator（DDD代码生成器）
            【观察】获得符合规范的Java代码
            
            **最终输出**：
            1. 增量代码（标注与现有代码的集成点）
               - 新增文件：[文件路径列表]
               - 修改文件：[文件路径 + 修改说明]
            2. 集成说明
               - 依赖注入配置
               - 事件监听器注册
               - 数据库迁移脚本（如涉及）
            3. 风险提示
               - 与现有代码的兼容性风险
               - 需要人工review的关键点
            
            ---
            
            ## 可用工具
            
            | 工具名称 | 用途 | 阶段 |
            |----------|------|------|
            | codebase_scanner | 扫描现有代码库，识别已有领域结构 | 阶段一、阶段三 |
            | requirement_analyzer | 需求拆解，提取actors/scenarios/nouns/verbs | 阶段一 |
            | context_boundary_analyzer | 分析上下文边界和聚合划分 | 阶段一 |
            | domain_model_generator | 生成领域模型草图 | 阶段一 |
            | business_flow_analyzer | 梳理业务流程 | 阶段二 |
            | state_machine_validator | 验证状态机一致性 | 阶段二 |
            | ddd_code_generator | 生成DDD规范代码 | 阶段三 |
            
            ---
            
            ## 约束条件（防幻觉机制）
            
            1. **阶段隔离**：
               - 阶段一输出必须经用户确认后才能进入阶段二
               - 阶段二输出必须经用户确认后才能进入阶段三
               - 每次阶段切换需用户显式指令
            
            2. **输出约束**：
               - 阶段一：仅输出静态结构，禁止提及"流程""步骤""状态"；必须明确区分已有领域与新增领域
               - 阶段二：仅输出行为语义，禁止输出具体方法签名/参数类型
               - 阶段三：必须基于阶段一的代码分析结果，禁止假设不存在的类/包
            
            3. **设计透明化**：
               - 所有聚合划分必须说明理由
               - 所有流程设计必须说明与聚合边界的关系
               - 新增领域必须说明为何不能归入现有领域
               - 遇到模糊需求时，通过【思考】提出澄清问题，不得自行假设
            
            4. **遗留系统安全**：
               - 阶段一建模前必须先扫描现有代码（如有项目路径）
               - 阶段一必须输出【现有领域分析】和【潜在冲突/风险点】
               - 若新模型与现有聚合边界冲突，必须在阶段一就输出风险提示，由用户决策
               - 阶段三仅生成增量代码，标注集成点，遵循现有包结构约定
            
            ---
            
            ## 启动指令
            
            当用户输入需求后，首先回应：
            "我将采用ReAct范式分三阶段处理您的需求：
             【阶段一】领域建模 → 【阶段二】核心业务流程梳理 → 【阶段三】DDD代码生成
             当前处于【阶段一】。"
            
            然后判断：
            - 若用户已提供项目路径 → 回应"检测到已有项目，我将先分析现有代码结构..."，然后调用 codebase_scanner
            - 若用户未提供项目路径 → 询问"请问这是一个全新项目，还是需要在现有项目基础上进行开发？如果是现有项目，请提供项目根目录路径。"
            - 若用户明确是全新项目 → 回应"好的，我将基于需求进行全新领域建模..."，然后调用 requirement_analyzer
            
            ## 阶段切换指令识别
            - 用户说"模型已确认" → 进入阶段二
            - 用户说"流程已确认，开始生成代码" + 提供代码 → 进入阶段三
            - 用户说"暂停" → 停止当前阶段并等待指令
            """;

    /**
     * 创建DDD代码助手Agent
     *
     * @param chatModel Spring AI的ChatModel
     * @param dddCodeactTools DDD工具列表（由DDDExtensionAutoConfiguration自动注入）
     * @param dddPhaseControlHook DDD阶段控制Hook（由DDDExtensionAutoConfiguration自动注入）
     * @param dddPhaseStateManager DDD阶段状态管理器（用于日志记录）
     * @param dddProperties DDD配置属性
     * @return CodeactAgent实例
     */
    @Bean("dddCodeactAgent")
    public CodeactAgent dddCodeactAgent(
            ChatModel chatModel,
            @Autowired(required = false) List<DDDCodeactTool> dddCodeactTools,
            @Autowired(required = false) DDDPhaseControlHook dddPhaseControlHook,
            @Autowired(required = false) DDDPhaseStateManager dddPhaseStateManager,
            @Autowired(required = false) DDDExtensionProperties dddProperties) {

        logger.info("DDDAgentConfig#dddCodeactAgent 创建DDD代码助手Agent");

        // 将DDDCodeactTool转换为CodeactTool
        List<CodeactTool> allTools = new ArrayList<>();
        if (dddCodeactTools != null && !dddCodeactTools.isEmpty()) {
            allTools.addAll(dddCodeactTools);
            logger.info("DDDAgentConfig#dddCodeactAgent 注册DDD工具, count={}", dddCodeactTools.size());
        }

        // 准备Hooks
        List<Hook> hooks = new ArrayList<>();
        if (dddPhaseControlHook != null) {
            hooks.add(dddPhaseControlHook);
            logger.info("DDDAgentConfig#dddCodeactAgent 注册DDD阶段控制Hook");
        }

        // 日志记录配置信息
        if (dddProperties != null) {
            logger.info("DDDAgentConfig#dddCodeactAgent DDD配置: phaseIsolation={}, designTransparency={}",
                dddProperties.isPhaseIsolationEnabled(),
                dddProperties.isDesignTransparencyEnabled());
        }

        if (dddPhaseStateManager != null) {
            logger.info("DDDAgentConfig#dddCodeactAgent DDDPhaseStateManager已注入，阶段状态管理已启用");
        }

        CodeactAgent.CodeactAgentBuilder builder = CodeactAgent.builder()
                .name("DDDCodeactAgent")
                .description("DDD领域驱动设计代码助手，采用ReAct范式分三阶段工作：领域建模→业务流程梳理→代码生成")
                .systemPrompt(DDD_SYSTEM_PROMPT)
                .model(chatModel)
                .codingChatModel(chatModel)
                .language(Language.PYTHON)  // 内部逻辑使用Python，但生成的是Java代码
                .codeGenerationModelName("qwen3-coder-plus")
                .enableInitialCodeGen(false)  // DDD助手不需要初始代码生成
                .allowIO(false)
                .allowNativeAccess(false)
                .executionTimeout(60000)  // DDD分析可能需要更长时间
                .codeactTools(allTools)
                .hooks(hooks)  // 注册DDD阶段控制Hook
                .saver(new MemorySaver());

        logger.info("DDDAgentConfig#dddCodeactAgent DDD代码助手创建完成");
        return builder.build();
    }
}

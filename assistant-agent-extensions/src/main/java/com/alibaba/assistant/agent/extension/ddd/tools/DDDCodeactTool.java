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
package com.alibaba.assistant.agent.extension.ddd.tools;

import com.alibaba.assistant.agent.common.tools.CodeactTool;

/**
 * DDD 工具的标记接口。
 *
 * <p>所有 DDD 相关的工具都应该实现此接口，以便于统一管理和注入。
 * 
 * <p>DDD 工具体系包含七个核心工具：
 * <ul>
 * <li>需求拆解器 (RequirementAnalyzerTool) - 阶段一输入准备</li>
 * <li>上下文边界分析器 (ContextBoundaryAnalyzerTool) - 阶段一聚合设计</li>
 * <li>领域模型生成器 (DomainModelGeneratorTool) - 阶段一输出</li>
 * <li>业务流程梳理器 (BusinessFlowAnalyzerTool) - 阶段二输入准备</li>
 * <li>状态机验证器 (StateMachineValidatorTool) - 阶段二一致性检查</li>
 * <li>代码库扫描器 (CodebaseScanner Tool) - 阶段三上下文感知</li>
 * <li>DDD代码生成器 (DDDCodeGeneratorTool) - 阶段三输出</li>
 * </ul>
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
public interface DDDCodeactTool extends CodeactTool {

    /**
     * 获取工具所属的DDD阶段。
     * 
     * @return DDD阶段枚举值
     */
    DDDPhase getPhase();

    /**
     * DDD三阶段枚举
     */
    enum DDDPhase {
        /**
         * 阶段一：领域建模（禁止生成任何代码）
         */
        PHASE_ONE_DOMAIN_MODELING,
        
        /**
         * 阶段二：核心业务流程梳理（禁止生成代码，聚焦行为建模）
         */
        PHASE_TWO_BUSINESS_FLOW,
        
        /**
         * 阶段三：DDD规范代码生成（需结合现有代码）
         */
        PHASE_THREE_CODE_GENERATION
    }
}

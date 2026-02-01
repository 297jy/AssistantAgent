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
package com.alibaba.assistant.agent.extension.ddd;

import com.alibaba.assistant.agent.extension.ddd.model.DDDPhaseState;
import com.alibaba.assistant.agent.extension.ddd.model.DDDPhaseState.Phase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * DDD阶段状态管理器。
 *
 * <p>管理DDD三阶段工作流的状态：
 * <ul>
 * <li>阶段一：领域建模 → 等待确认</li>
 * <li>阶段二：业务流程梳理 → 等待确认</li>
 * <li>阶段三：代码生成</li>
 * </ul>
 *
 * <p>支持多会话并发，每个会话独立维护状态。
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
public class DDDPhaseStateManager {

    private static final Logger logger = LoggerFactory.getLogger(DDDPhaseStateManager.class);

    /**
     * 会话ID -> 阶段状态的映射
     */
    private final Map<String, DDDPhaseState> sessionStates = new ConcurrentHashMap<>();

    /**
     * 获取或创建会话状态。
     *
     * @param sessionId 会话ID
     * @return 阶段状态
     */
    public DDDPhaseState getOrCreateState(String sessionId) {
        return sessionStates.computeIfAbsent(sessionId, id -> {
            logger.info("DDDPhaseStateManager#getOrCreateState 创建新会话状态: sessionId={}", id);
            return new DDDPhaseState();
        });
    }

    /**
     * 获取当前阶段。
     *
     * @param sessionId 会话ID
     * @return 当前阶段
     */
    public Phase getCurrentPhase(String sessionId) {
        DDDPhaseState state = getOrCreateState(sessionId);
        return state.getCurrentPhase();
    }

    /**
     * 开始阶段一：领域建模。
     *
     * @param sessionId 会话ID
     * @param requirement 原始需求
     */
    public void startPhaseOne(String sessionId, String requirement) {
        DDDPhaseState state = getOrCreateState(sessionId);
        
        if (state.getCurrentPhase() != Phase.INITIAL) {
            logger.warn("DDDPhaseStateManager#startPhaseOne 非法状态转换: current={}", 
                state.getCurrentPhase());
            throw new IllegalStateException("只能从INITIAL状态开始阶段一");
        }
        
        state.setOriginalRequirement(requirement);
        state.setCurrentPhase(Phase.PHASE_ONE_DOMAIN_MODELING);
        
        logger.info("DDDPhaseStateManager#startPhaseOne 开始阶段一: sessionId={}", sessionId);
    }

    /**
     * 完成阶段一输出，进入等待确认状态。
     *
     * @param sessionId 会话ID
     * @param domainModel 领域模型
     */
    public void completePhaseOneOutput(String sessionId, DDDPhaseState.DomainModel domainModel) {
        DDDPhaseState state = getOrCreateState(sessionId);
        
        if (state.getCurrentPhase() != Phase.PHASE_ONE_DOMAIN_MODELING) {
            logger.warn("DDDPhaseStateManager#completePhaseOneOutput 非法状态: current={}", 
                state.getCurrentPhase());
            throw new IllegalStateException("只能在阶段一完成输出");
        }
        
        state.setDomainModel(domainModel);
        state.setCurrentPhase(Phase.AWAITING_PHASE_ONE_CONFIRMATION);
        
        logger.info("DDDPhaseStateManager#completePhaseOneOutput 等待阶段一确认: sessionId={}", sessionId);
    }

    /**
     * 确认阶段一，进入阶段二。
     *
     * @param sessionId 会话ID
     * @return 是否成功
     */
    public boolean confirmPhaseOne(String sessionId) {
        DDDPhaseState state = getOrCreateState(sessionId);
        
        if (state.getCurrentPhase() != Phase.AWAITING_PHASE_ONE_CONFIRMATION) {
            logger.warn("DDDPhaseStateManager#confirmPhaseOne 非法状态: current={}", 
                state.getCurrentPhase());
            return false;
        }
        
        state.setPhaseOneConfirmed(true);
        state.setCurrentPhase(Phase.PHASE_TWO_BUSINESS_FLOW);
        
        logger.info("DDDPhaseStateManager#confirmPhaseOne 进入阶段二: sessionId={}", sessionId);
        return true;
    }

    /**
     * 完成阶段二输出，进入等待确认状态。
     *
     * @param sessionId 会话ID
     * @param businessFlows 业务流程列表
     */
    public void completePhaseTwoOutput(String sessionId, java.util.List<DDDPhaseState.BusinessFlow> businessFlows) {
        DDDPhaseState state = getOrCreateState(sessionId);
        
        if (state.getCurrentPhase() != Phase.PHASE_TWO_BUSINESS_FLOW) {
            logger.warn("DDDPhaseStateManager#completePhaseTwoOutput 非法状态: current={}", 
                state.getCurrentPhase());
            throw new IllegalStateException("只能在阶段二完成输出");
        }
        
        state.setBusinessFlows(businessFlows);
        state.setCurrentPhase(Phase.AWAITING_PHASE_TWO_CONFIRMATION);
        
        logger.info("DDDPhaseStateManager#completePhaseTwoOutput 等待阶段二确认: sessionId={}", sessionId);
    }

    /**
     * 确认阶段二，进入阶段三。
     *
     * @param sessionId 会话ID
     * @param existingCode 用户提供的现有代码
     * @return 是否成功
     */
    public boolean confirmPhaseTwo(String sessionId, String existingCode) {
        DDDPhaseState state = getOrCreateState(sessionId);
        
        if (state.getCurrentPhase() != Phase.AWAITING_PHASE_TWO_CONFIRMATION) {
            logger.warn("DDDPhaseStateManager#confirmPhaseTwo 非法状态: current={}", 
                state.getCurrentPhase());
            return false;
        }
        
        if (existingCode == null || existingCode.isBlank()) {
            logger.warn("DDDPhaseStateManager#confirmPhaseTwo 缺少现有代码: sessionId={}", sessionId);
            return false;
        }
        
        state.setPhaseTwoConfirmed(true);
        state.setExistingCode(existingCode);
        state.setCurrentPhase(Phase.PHASE_THREE_CODE_GENERATION);
        
        logger.info("DDDPhaseStateManager#confirmPhaseTwo 进入阶段三: sessionId={}", sessionId);
        return true;
    }

    /**
     * 完成阶段三，标记整个流程完成。
     *
     * @param sessionId 会话ID
     * @param generatedCode 生成的代码
     */
    public void completePhaseThree(String sessionId, DDDPhaseState.GeneratedCode generatedCode) {
        DDDPhaseState state = getOrCreateState(sessionId);
        
        if (state.getCurrentPhase() != Phase.PHASE_THREE_CODE_GENERATION) {
            logger.warn("DDDPhaseStateManager#completePhaseThree 非法状态: current={}", 
                state.getCurrentPhase());
            throw new IllegalStateException("只能在阶段三完成输出");
        }
        
        state.setGeneratedCode(generatedCode);
        state.setCurrentPhase(Phase.COMPLETED);
        
        logger.info("DDDPhaseStateManager#completePhaseThree DDD流程完成: sessionId={}", sessionId);
    }

    /**
     * 检测用户输入是否为阶段确认指令。
     *
     * @param userInput 用户输入
     * @return 确认类型：PHASE_ONE_CONFIRM, PHASE_TWO_CONFIRM, PAUSE, 或 null
     */
    public String detectConfirmationCommand(String userInput) {
        if (userInput == null) return null;
        
        String normalized = userInput.trim().toLowerCase();
        
        // 阶段一确认
        if (normalized.contains("模型已确认") || normalized.contains("模型确认") 
                || normalized.contains("领域模型确认")) {
            return "PHASE_ONE_CONFIRM";
        }
        
        // 阶段二确认（必须包含代码）
        if ((normalized.contains("流程已确认") || normalized.contains("流程确认"))
                && (normalized.contains("开始生成代码") || normalized.contains("生成代码"))) {
            return "PHASE_TWO_CONFIRM";
        }
        
        // 暂停指令
        if (normalized.equals("暂停") || normalized.contains("停止") || normalized.contains("中断")) {
            return "PAUSE";
        }
        
        return null;
    }

    /**
     * 检查是否允许使用特定阶段的工具。
     *
     * @param sessionId 会话ID
     * @param toolPhase 工具所属阶段
     * @return 是否允许
     */
    public boolean isToolAllowed(String sessionId, com.alibaba.assistant.agent.extension.ddd.tools.DDDCodeactTool.DDDPhase toolPhase) {
        DDDPhaseState state = getOrCreateState(sessionId);
        Phase currentPhase = state.getCurrentPhase();
        
        switch (toolPhase) {
            case PHASE_ONE_DOMAIN_MODELING:
                return currentPhase == Phase.INITIAL 
                    || currentPhase == Phase.PHASE_ONE_DOMAIN_MODELING;
            
            case PHASE_TWO_BUSINESS_FLOW:
                return currentPhase == Phase.PHASE_TWO_BUSINESS_FLOW
                    || state.isPhaseOneConfirmed();
            
            case PHASE_THREE_CODE_GENERATION:
                return currentPhase == Phase.PHASE_THREE_CODE_GENERATION
                    || state.isPhaseTwoConfirmed();
            
            default:
                return false;
        }
    }

    /**
     * 获取当前阶段的引导提示。
     *
     * @param sessionId 会话ID
     * @return 引导提示文本
     */
    public String getPhaseGuidance(String sessionId) {
        DDDPhaseState state = getOrCreateState(sessionId);
        
        switch (state.getCurrentPhase()) {
            case INITIAL:
                return "我将采用ReAct范式分三阶段处理您的需求：\n" +
                       "【阶段一】领域建模 → 【阶段二】核心业务流程梳理 → 【阶段三】DDD代码生成\n" +
                       "当前处于【阶段一】，请提供您的需求描述。";
            
            case PHASE_ONE_DOMAIN_MODELING:
                return "当前处于【阶段一：领域建模】\n" +
                       "正在分析需求，识别领域概念和聚合边界...";
            
            case AWAITING_PHASE_ONE_CONFIRMATION:
                return "【阶段一输出完成】\n" +
                       "请确认以上领域模型。确认后请说「模型已确认」进入阶段二。";
            
            case PHASE_TWO_BUSINESS_FLOW:
                return "进入【阶段二：核心业务流程梳理】\n" +
                       "基于确认的领域模型，梳理业务行为...";
            
            case AWAITING_PHASE_TWO_CONFIRMATION:
                return "【阶段二输出完成】\n" +
                       "请确认以上业务流程。确认后请说「流程已确认，开始生成代码」并提供现有代码片段。";
            
            case PHASE_THREE_CODE_GENERATION:
                return "进入【阶段三：DDD代码生成】\n" +
                       "结合现有代码上下文，生成增量DDD代码...";
            
            case COMPLETED:
                return "【DDD代码生成完成】\n" +
                       "已生成符合DDD规范的增量代码，请查看生成结果和集成说明。";
            
            default:
                return "";
        }
    }

    /**
     * 重置会话状态。
     *
     * @param sessionId 会话ID
     */
    public void resetSession(String sessionId) {
        sessionStates.remove(sessionId);
        logger.info("DDDPhaseStateManager#resetSession 重置会话: sessionId={}", sessionId);
    }

    /**
     * 清理过期会话（可由定时任务调用）。
     *
     * @param maxSessions 最大保留会话数
     */
    public void cleanupSessions(int maxSessions) {
        if (sessionStates.size() > maxSessions) {
            // 简单的清理策略：移除一半
            int toRemove = sessionStates.size() / 2;
            sessionStates.keySet().stream()
                .limit(toRemove)
                .forEach(sessionStates::remove);
            logger.info("DDDPhaseStateManager#cleanupSessions 清理会话: removed={}", toRemove);
        }
    }
}

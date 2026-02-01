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
package com.alibaba.assistant.agent.extension.ddd.hook;

import com.alibaba.assistant.agent.common.hook.AgentPhase;
import com.alibaba.assistant.agent.common.hook.HookPhases;
import com.alibaba.assistant.agent.extension.ddd.DDDPhaseStateManager;
import com.alibaba.assistant.agent.extension.ddd.config.DDDExtensionProperties;
import com.alibaba.assistant.agent.extension.ddd.model.DDDPhaseState;
import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.RunnableConfig;
import com.alibaba.cloud.ai.graph.agent.hook.AgentHook;
import com.alibaba.cloud.ai.graph.agent.hook.HookPosition;
import com.alibaba.cloud.ai.graph.agent.hook.HookPositions;
import com.alibaba.cloud.ai.graph.agent.hook.JumpTo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * DDD阶段控制Hook。
 *
 * <p>在Agent执行前控制DDD三阶段工作流：
 * <ul>
 * <li>检测用户的阶段确认指令（"模型已确认"、"流程已确认"等）</li>
 * <li>管理阶段状态转换</li>
 * <li>在系统提示中添加阶段引导信息</li>
 * </ul>
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
@HookPhases(AgentPhase.REACT)
@HookPositions(HookPosition.BEFORE_AGENT)
public class DDDPhaseControlHook extends AgentHook {

    private static final Logger logger = LoggerFactory.getLogger(DDDPhaseControlHook.class);

    private final DDDPhaseStateManager stateManager;
    private final DDDExtensionProperties properties;

    public DDDPhaseControlHook(DDDPhaseStateManager stateManager, DDDExtensionProperties properties) {
        this.stateManager = stateManager;
        this.properties = properties;
        logger.info("DDDPhaseControlHook#<init> 初始化DDD阶段控制Hook");
    }

    @Override
    public String getName() {
        return "DDDPhaseControlHook";
    }

    @Override
    public List<JumpTo> canJumpTo() {
        // 不跳转，继续正常执行
        return List.of();
    }

    @Override
    @SuppressWarnings("unchecked")
    public CompletableFuture<Map<String, Object>> beforeAgent(OverAllState state, RunnableConfig config) {
        String sessionId = extractSessionId(state, config);
        String userInput = extractUserInput(state);
        
        logger.info("DDDPhaseControlHook#beforeAgent sessionId={}, userInput预览={}", 
            sessionId, userInput != null ? userInput.substring(0, Math.min(50, userInput.length())) : "null");

        Map<String, Object> updates = new HashMap<>();

        // 检测是否为阶段确认指令
        String confirmCommand = stateManager.detectConfirmationCommand(userInput);
        
        if (confirmCommand != null) {
            logger.info("DDDPhaseControlHook#beforeAgent 检测到确认指令: {}", confirmCommand);
            
            switch (confirmCommand) {
                case "PHASE_ONE_CONFIRM":
                    if (stateManager.confirmPhaseOne(sessionId)) {
                        logger.info("DDDPhaseControlHook#beforeAgent 阶段一确认成功，进入阶段二");
                    }
                    break;
                    
                case "PHASE_TWO_CONFIRM":
                    // 阶段二确认需要检查是否提供了代码
                    String existingCode = extractExistingCode(userInput);
                    if (existingCode != null && stateManager.confirmPhaseTwo(sessionId, existingCode)) {
                        logger.info("DDDPhaseControlHook#beforeAgent 阶段二确认成功，进入阶段三");
                        // 将现有代码存储到状态中供工具使用
                        updates.put("ddd_existing_code", existingCode);
                    } else {
                        logger.warn("DDDPhaseControlHook#beforeAgent 阶段二确认失败：缺少现有代码");
                    }
                    break;
                    
                case "PAUSE":
                    logger.info("DDDPhaseControlHook#beforeAgent 用户暂停流程");
                    break;
            }
        } else {
            // 非确认指令，检查是否需要初始化阶段一
            DDDPhaseState.Phase currentPhase = stateManager.getCurrentPhase(sessionId);
            if (currentPhase == DDDPhaseState.Phase.INITIAL && userInput != null && !userInput.isBlank()) {
                // 用户首次输入需求，启动阶段一
                stateManager.startPhaseOne(sessionId, userInput);
                logger.info("DDDPhaseControlHook#beforeAgent 启动阶段一：领域建模");
            }
        }

        // 将当前阶段信息添加到状态中，供工具使用
        DDDPhaseState.Phase currentPhase = stateManager.getCurrentPhase(sessionId);
        updates.put("ddd_current_phase", currentPhase.name());
        updates.put("ddd_session_id", sessionId);

        // 获取阶段引导信息并注入到messages中
        String guidance = stateManager.getPhaseGuidance(sessionId);
        if (guidance != null && !guidance.isEmpty()) {
            updates.put("ddd_phase_guidance", guidance);
            
            // 尝试将引导信息注入到消息中
            List<Message> messages = (List<Message>) state.value("messages").orElse(new ArrayList<>());
            List<Message> newMessages = injectPhaseGuidance(messages, guidance, currentPhase);
            if (newMessages != messages) {
                updates.put("messages", newMessages);
            }
        }

        return CompletableFuture.completedFuture(updates);
    }

    /**
     * 将阶段引导信息注入到消息列表中
     */
    private List<Message> injectPhaseGuidance(List<Message> messages, String guidance, DDDPhaseState.Phase phase) {
        // 只在特定阶段注入引导信息
        if (phase == DDDPhaseState.Phase.INITIAL || 
            phase == DDDPhaseState.Phase.AWAITING_PHASE_ONE_CONFIRMATION ||
            phase == DDDPhaseState.Phase.AWAITING_PHASE_TWO_CONFIRMATION) {
            
            // 构建阶段提示
            String phasePrompt = "\n\n【当前DDD阶段状态】\n" + guidance;
            
            // 查找并更新SystemMessage
            List<Message> newMessages = new ArrayList<>(messages);
            boolean foundSystem = false;
            
            for (int i = 0; i < newMessages.size(); i++) {
                Message msg = newMessages.get(i);
                if (msg instanceof SystemMessage) {
                    // 追加到现有SystemMessage
                    String existingContent = msg.getText();
                    if (!existingContent.contains("【当前DDD阶段状态】")) {
                        newMessages.set(i, new SystemMessage(existingContent + phasePrompt));
                    }
                    foundSystem = true;
                    break;
                }
            }
            
            if (!foundSystem && !newMessages.isEmpty()) {
                // 在开头添加SystemMessage
                newMessages.add(0, new SystemMessage(phasePrompt));
            }
            
            return newMessages;
        }
        
        return messages;
    }

    /**
     * 从状态中提取会话ID
     */
    private String extractSessionId(OverAllState state, RunnableConfig config) {
        // 尝试从config的metadata获取
        if (config != null && config.metadata().isPresent()) {
            Map<String, Object> metadata = config.metadata().get();
            if (metadata.containsKey("session_id")) {
                return metadata.get("session_id").toString();
            }
            if (metadata.containsKey("thread_id")) {
                return metadata.get("thread_id").toString();
            }
        }
        
        // 尝试从状态中获取
        if (state != null) {
            Object sessionId = state.value("session_id").orElse(null);
            if (sessionId != null) {
                return sessionId.toString();
            }
        }
        
        // 如果没有，使用线程ID作为临时会话ID
        return "ddd_session_" + Thread.currentThread().threadId();
    }

    /**
     * 从状态中提取用户输入
     */
    @SuppressWarnings("unchecked")
    private String extractUserInput(OverAllState state) {
        if (state == null) return null;
        
        // 尝试从input字段获取
        String input = state.value("input", String.class).orElse(null);
        if (input != null && !input.isBlank()) {
            return input;
        }
        
        // 尝试从messages中获取最新的用户消息
        List<Message> messages = (List<Message>) state.value("messages").orElse(null);
        if (messages != null) {
            // 从后往前找最新的用户消息
            for (int i = messages.size() - 1; i >= 0; i--) {
                Message msg = messages.get(i);
                if (msg instanceof UserMessage) {
                    return msg.getText();
                }
            }
        }
        
        return null;
    }

    /**
     * 从用户输入中提取现有代码
     */
    private String extractExistingCode(String userInput) {
        if (userInput == null) return null;
        
        // 查找代码块标记
        int codeStart = userInput.indexOf("```");
        if (codeStart >= 0) {
            int codeEnd = userInput.indexOf("```", codeStart + 3);
            if (codeEnd > codeStart) {
                String code = userInput.substring(codeStart + 3, codeEnd);
                // 移除语言标记（如java）
                int newlineIndex = code.indexOf('\n');
                if (newlineIndex > 0 && newlineIndex < 20) {
                    code = code.substring(newlineIndex + 1);
                }
                return code.trim();
            }
        }
        
        // 查找package或import关键字作为Java代码的标识
        if (userInput.contains("package ") || userInput.contains("import ") || 
            userInput.contains("public class ") || userInput.contains("@Entity")) {
            // 尝试提取Java代码部分
            int start = userInput.indexOf("package ");
            if (start < 0) start = userInput.indexOf("import ");
            if (start < 0) start = userInput.indexOf("@");
            if (start < 0) start = userInput.indexOf("public class ");
            
            if (start >= 0) {
                return userInput.substring(start).trim();
            }
        }
        
        return null;
    }
}

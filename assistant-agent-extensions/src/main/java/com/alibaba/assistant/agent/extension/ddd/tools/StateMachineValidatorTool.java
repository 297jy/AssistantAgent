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

import org.springframework.ai.chat.model.ToolContext;

import java.util.*;

/**
 * 状态机验证器 - DDD阶段二工具。
 *
 * <p>验证业务流程是否破坏聚合边界的一致性：
 * <ul>
 * <li>检查是否存在跨聚合事务</li>
 * <li>验证状态变迁的合法性</li>
 * <li>确认事件触发的正确性</li>
 * </ul>
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
public class StateMachineValidatorTool extends AbstractDDDCodeactTool {

    private static final String TOOL_NAME = "state_machine_validator";
    
    private static final String DESCRIPTION = """
            状态机验证器 - 验证业务流程是否符合DDD聚合边界原则。
            
            输入：业务流程分析结果（来自business_flow_analyzer）
            输出：JSON格式的验证结果，包含：
            - is_valid: 是否通过验证
            - violations: 违规项列表
            - warnings: 警告项列表
            - suggestions: 改进建议
            
            验证规则：
            1. 一个事务只能修改一个聚合
            2. 跨聚合操作必须通过领域事件
            3. 状态变迁必须在聚合边界内完成
            
            使用场景：DDD阶段二的一致性检查。
            """;

    private static final String INPUT_SCHEMA = """
            {
                "type": "object",
                "properties": {
                    "business_flows": {
                        "type": "object",
                        "description": "业务流程分析结果"
                    },
                    "domain_model": {
                        "type": "object",
                        "description": "确认的领域模型（可选，用于交叉验证）"
                    }
                },
                "required": ["business_flows"]
            }
            """;

    public StateMachineValidatorTool() {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA);
    }

    @Override
    public DDDPhase getPhase() {
        return DDDPhase.PHASE_TWO_BUSINESS_FLOW;
    }

    @Override
    protected String doExecute(Map<String, Object> params, ToolContext toolContext) {
        @SuppressWarnings("unchecked")
        Map<String, Object> businessFlows = (Map<String, Object>) params.get("business_flows");
        
        if (businessFlows == null) {
            return buildErrorResponse("business_flows不能为空");
        }

        @SuppressWarnings("unchecked")
        Map<String, Object> domainModel = (Map<String, Object>) params.get("domain_model");

        logger.info("StateMachineValidatorTool#doExecute 验证业务流程");

        Map<String, Object> result = validateStateMachine(businessFlows, domainModel);
        
        return buildSuccessResponse(result);
    }

    private Map<String, Object> validateStateMachine(
            Map<String, Object> businessFlows, 
            Map<String, Object> domainModel) {
        
        Map<String, Object> result = new LinkedHashMap<>();
        List<Map<String, Object>> violations = new ArrayList<>();
        List<Map<String, Object>> warnings = new ArrayList<>();
        List<String> suggestions = new ArrayList<>();
        
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> flows = (List<Map<String, Object>>) 
            businessFlows.getOrDefault("flows", Collections.emptyList());
        
        for (Map<String, Object> flow : flows) {
            // 验证每个流程
            validateFlow(flow, violations, warnings, suggestions);
        }
        
        // 判断是否通过验证
        boolean isValid = violations.isEmpty();
        
        result.put("is_valid", isValid);
        result.put("violations", violations);
        result.put("warnings", warnings);
        result.put("suggestions", suggestions);
        result.put("validation_summary", generateValidationSummary(isValid, violations.size(), warnings.size()));
        result.put("formatted_output", generateFormattedOutput(result));
        
        return result;
    }

    private void validateFlow(Map<String, Object> flow, 
            List<Map<String, Object>> violations,
            List<Map<String, Object>> warnings,
            List<String> suggestions) {
        
        String flowName = (String) flow.get("name");
        @SuppressWarnings("unchecked")
        List<String> involvedAggregates = (List<String>) flow.getOrDefault("involved_aggregates", Collections.emptyList());
        String primaryAggregate = (String) flow.get("primary_aggregate");
        
        // 规则1: 检查跨聚合事务
        if (involvedAggregates.size() > 1) {
            validateCrossAggregateTransaction(flowName, involvedAggregates, 
                flow, violations, warnings, suggestions);
        }
        
        // 规则2: 验证状态变迁
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> steps = (List<Map<String, Object>>) 
            flow.getOrDefault("main_success_scenario", Collections.emptyList());
        validateStateTransitions(flowName, steps, primaryAggregate, violations, warnings);
        
        // 规则3: 验证事件触发
        validateEventTriggers(flowName, steps, violations, warnings);
    }

    private void validateCrossAggregateTransaction(String flowName, 
            List<String> aggregates,
            Map<String, Object> flow,
            List<Map<String, Object>> violations,
            List<Map<String, Object>> warnings,
            List<String> suggestions) {
        
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> steps = (List<Map<String, Object>>) 
            flow.getOrDefault("main_success_scenario", Collections.emptyList());
        
        // 检查是否在同一步骤中修改多个聚合
        Set<String> modifiedAggregatesInStep = new HashSet<>();
        
        for (Map<String, Object> step : steps) {
            String operationObject = (String) step.get("operation_object");
            String stateTransition = (String) step.get("state_transition");
            
            // 如果有状态变迁，说明在修改聚合
            if (stateTransition != null && !stateTransition.isEmpty()) {
                // 从操作对象中提取聚合名
                for (String aggregate : aggregates) {
                    if (operationObject != null && operationObject.contains(aggregate)) {
                        modifiedAggregatesInStep.add(aggregate);
                    }
                }
            }
        }
        
        // 如果一个流程中修改了多个聚合，检查是否使用了领域事件
        if (modifiedAggregatesInStep.size() > 1) {
            boolean hasEventDrivenCommunication = steps.stream()
                .anyMatch(step -> {
                    String eventTrigger = (String) step.get("event_trigger");
                    return eventTrigger != null && !eventTrigger.isEmpty();
                });
            
            if (!hasEventDrivenCommunication) {
                violations.add(createViolation(
                    "CROSS_AGGREGATE_TRANSACTION",
                    flowName,
                    String.format("流程[%s]在同一事务中修改了多个聚合[%s]，但未使用领域事件进行解耦",
                        flowName, modifiedAggregatesInStep),
                    "使用领域事件进行跨聚合通信，确保一个事务只修改一个聚合"
                ));
            } else {
                warnings.add(createWarning(
                    "CROSS_AGGREGATE_COMMUNICATION",
                    flowName,
                    String.format("流程[%s]涉及多个聚合[%s]，已使用领域事件进行通信",
                        flowName, modifiedAggregatesInStep),
                    "请确保下游聚合的事件处理是异步的，以保证最终一致性"
                ));
            }
            
            suggestions.add(String.format(
                "建议为流程[%s]设计补偿机制，处理跨聚合操作可能的失败场景", flowName));
        }
    }

    private void validateStateTransitions(String flowName,
            List<Map<String, Object>> steps,
            String primaryAggregate,
            List<Map<String, Object>> violations,
            List<Map<String, Object>> warnings) {
        
        for (Map<String, Object> step : steps) {
            String stateTransition = (String) step.get("state_transition");
            String operationObject = (String) step.get("operation_object");
            
            if (stateTransition != null && !stateTransition.isEmpty()) {
                // 验证状态变迁是否发生在正确的聚合上
                if (operationObject != null && !operationObject.contains(primaryAggregate) 
                        && !operationObject.contains("Repository") 
                        && !operationObject.contains("Service")) {
                    warnings.add(createWarning(
                        "STATE_TRANSITION_SCOPE",
                        flowName,
                        String.format("步骤[%s]的状态变迁发生在非主聚合[%s]上", 
                            step.get("description"), operationObject),
                        "确认该状态变迁是通过领域事件异步触发的"
                    ));
                }
            }
        }
    }

    private void validateEventTriggers(String flowName,
            List<Map<String, Object>> steps,
            List<Map<String, Object>> violations,
            List<Map<String, Object>> warnings) {
        
        // 检查状态变迁后是否触发了相应的领域事件
        for (Map<String, Object> step : steps) {
            String stateTransition = (String) step.get("state_transition");
            String eventTrigger = (String) step.get("event_trigger");
            
            if (stateTransition != null && !stateTransition.isEmpty()) {
                if (eventTrigger == null || eventTrigger.isEmpty()) {
                    warnings.add(createWarning(
                        "MISSING_DOMAIN_EVENT",
                        flowName,
                        String.format("步骤[%s]有状态变迁[%s]但未触发领域事件",
                            step.get("description"), stateTransition),
                        "考虑在状态变迁后触发领域事件，以便通知其他感兴趣的组件"
                    ));
                }
            }
        }
    }

    private Map<String, Object> createViolation(String code, String flowName, 
            String message, String recommendation) {
        Map<String, Object> violation = new LinkedHashMap<>();
        violation.put("code", code);
        violation.put("flow", flowName);
        violation.put("message", message);
        violation.put("recommendation", recommendation);
        violation.put("severity", "ERROR");
        return violation;
    }

    private Map<String, Object> createWarning(String code, String flowName, 
            String message, String recommendation) {
        Map<String, Object> warning = new LinkedHashMap<>();
        warning.put("code", code);
        warning.put("flow", flowName);
        warning.put("message", message);
        warning.put("recommendation", recommendation);
        warning.put("severity", "WARNING");
        return warning;
    }

    private String generateValidationSummary(boolean isValid, int violationCount, int warningCount) {
        if (isValid && warningCount == 0) {
            return "✅ 验证通过：所有业务流程符合DDD聚合边界原则";
        } else if (isValid) {
            return String.format("⚠️ 验证通过（有警告）：发现 %d 个警告项需要关注", warningCount);
        } else {
            return String.format("❌ 验证失败：发现 %d 个违规项，%d 个警告项", violationCount, warningCount);
        }
    }

    private String generateFormattedOutput(Map<String, Object> result) {
        StringBuilder sb = new StringBuilder();
        sb.append("【状态机验证结果】\n\n");
        
        sb.append("## 验证摘要\n");
        sb.append(result.get("validation_summary")).append("\n\n");
        
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> violations = (List<Map<String, Object>>) result.get("violations");
        if (!violations.isEmpty()) {
            sb.append("## ❌ 违规项\n");
            for (Map<String, Object> v : violations) {
                sb.append("- **[").append(v.get("code")).append("]** ")
                  .append(v.get("message")).append("\n");
                sb.append("  建议：").append(v.get("recommendation")).append("\n\n");
            }
        }
        
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> warnings = (List<Map<String, Object>>) result.get("warnings");
        if (!warnings.isEmpty()) {
            sb.append("## ⚠️ 警告项\n");
            for (Map<String, Object> w : warnings) {
                sb.append("- **[").append(w.get("code")).append("]** ")
                  .append(w.get("message")).append("\n");
                sb.append("  建议：").append(w.get("recommendation")).append("\n\n");
            }
        }
        
        @SuppressWarnings("unchecked")
        List<String> suggestions = (List<String>) result.get("suggestions");
        if (!suggestions.isEmpty()) {
            sb.append("## 💡 改进建议\n");
            for (String s : suggestions) {
                sb.append("- ").append(s).append("\n");
            }
        }
        
        boolean isValid = (boolean) result.get("is_valid");
        if (isValid) {
            sb.append("\n> ✅ 验证通过，可以进入阶段三：代码生成\n");
            sb.append("> 请说「流程已确认，开始生成代码」并提供现有代码片段。\n");
        } else {
            sb.append("\n> ❌ 验证未通过，请修正违规项后重新提交流程分析。\n");
        }
        
        return sb.toString();
    }

    @Override
    protected String getInputSchemaJson() {
        return INPUT_SCHEMA;
    }
}

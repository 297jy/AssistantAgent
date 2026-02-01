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
 * 业务流程梳理器 - DDD阶段二工具。
 *
 * <p>基于确认的领域模型和原始需求，梳理核心业务流程：
 * <ul>
 * <li>识别核心业务场景</li>
 * <li>分析主成功路径</li>
 * <li>识别异常路径</li>
 * <li>确定状态变迁</li>
 * </ul>
 *
 * <p>⚠️ 本工具仅输出行为语义，禁止输出具体Java类、方法实现、Spring注解。
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
public class BusinessFlowAnalyzerTool extends AbstractDDDCodeactTool {

    private static final String TOOL_NAME = "business_flow_analyzer";
    
    private static final String DESCRIPTION = """
            业务流程梳理器 - 基于领域模型梳理核心业务流程。
            
            输入：
            - confirmed_domain_model: 用户确认的领域模型（来自domain_model_generator）
            - original_requirement: 原始需求文本
            
            输出：JSON格式的业务流程清单，包含：
            - flows: 业务流程列表
              - name: 流程名称
              - trigger_condition: 触发条件
              - involved_aggregates: 涉及的聚合
              - main_success_scenario: 主成功场景
              - exception_paths: 异常路径
              - design_rationale: 设计理由
            
            ⚠️ 注意：本阶段仅描述领域行为语义，禁止输出具体方法实现。
            
            使用场景：DDD阶段二的输入准备。
            """;

    private static final String INPUT_SCHEMA = """
            {
                "type": "object",
                "properties": {
                    "confirmed_domain_model": {
                        "type": "object",
                        "description": "用户确认的领域模型"
                    },
                    "original_requirement": {
                        "type": "string",
                        "description": "原始需求文本"
                    },
                    "focus_scenarios": {
                        "type": "array",
                        "items": {"type": "string"},
                        "description": "可选的重点关注场景列表"
                    }
                },
                "required": ["confirmed_domain_model", "original_requirement"]
            }
            """;

    public BusinessFlowAnalyzerTool() {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA);
    }

    @Override
    public DDDPhase getPhase() {
        return DDDPhase.PHASE_TWO_BUSINESS_FLOW;
    }

    @Override
    protected String doExecute(Map<String, Object> params, ToolContext toolContext) {
        @SuppressWarnings("unchecked")
        Map<String, Object> domainModel = (Map<String, Object>) params.get("confirmed_domain_model");
        String requirement = (String) params.get("original_requirement");
        
        if (domainModel == null) {
            return buildErrorResponse("confirmed_domain_model不能为空");
        }
        if (requirement == null || requirement.isBlank()) {
            return buildErrorResponse("original_requirement不能为空");
        }

        @SuppressWarnings("unchecked")
        List<String> focusScenarios = (List<String>) params.getOrDefault("focus_scenarios", Collections.emptyList());

        logger.info("BusinessFlowAnalyzerTool#doExecute 梳理业务流程");

        Map<String, Object> result = analyzeBusinessFlows(domainModel, requirement, focusScenarios);
        
        return buildSuccessResponse(result);
    }

    private Map<String, Object> analyzeBusinessFlows(
            Map<String, Object> domainModel, 
            String requirement,
            List<String> focusScenarios) {
        
        Map<String, Object> result = new LinkedHashMap<>();
        
        // 提取领域模型中的聚合信息
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> contexts = (List<Map<String, Object>>) 
            domainModel.getOrDefault("bounded_contexts", Collections.emptyList());
        
        // 从需求中识别业务场景
        List<Map<String, Object>> flows = new ArrayList<>();
        
        // 为每个聚合生成核心业务流程
        for (Map<String, Object> context : contexts) {
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> aggregates = (List<Map<String, Object>>) 
                context.getOrDefault("aggregates", Collections.emptyList());
            
            for (Map<String, Object> aggregate : aggregates) {
                @SuppressWarnings("unchecked")
                Map<String, Object> root = (Map<String, Object>) aggregate.get("aggregate_root");
                if (root != null) {
                    String rootName = (String) root.get("name");
                    
                    // 生成创建流程
                    flows.add(generateCreateFlow(rootName, context, aggregate));
                    
                    // 生成更新流程
                    flows.add(generateUpdateFlow(rootName, context, aggregate));
                }
            }
        }
        
        // 识别跨聚合流程
        if (contexts.size() > 1) {
            flows.add(generateCrossAggregateFlow(contexts));
        }
        
        result.put("flows", flows);
        result.put("analysis_metadata", createAnalysisMetadata());
        result.put("formatted_output", generateFormattedOutput(flows));
        
        return result;
    }

    private Map<String, Object> generateCreateFlow(String rootName, 
            Map<String, Object> context, Map<String, Object> aggregate) {
        
        Map<String, Object> flow = new LinkedHashMap<>();
        flow.put("name", "创建" + rootName);
        flow.put("trigger_condition", "用户发起创建" + rootName + "请求");
        flow.put("involved_aggregates", Arrays.asList(rootName));
        flow.put("primary_aggregate", rootName);
        
        // 主成功场景
        List<Map<String, Object>> steps = new ArrayList<>();
        
        steps.add(createFlowStep(
            "验证创建请求参数",
            rootName + "聚合根",
            rootName + ".validateCreateRequest(request)",
            null,
            null,
            "参数必须满足业务规则约束"
        ));
        
        steps.add(createFlowStep(
            "创建" + rootName + "实例",
            rootName + "聚合根",
            rootName + ".create(params)",
            rootName + ".status → CREATED",
            rootName + "CreatedEvent",
            null
        ));
        
        steps.add(createFlowStep(
            "持久化" + rootName,
            rootName + "Repository",
            "repository.save(" + rootName.toLowerCase() + ")",
            null,
            null,
            "事务边界内完成持久化"
        ));
        
        flow.put("main_success_scenario", steps);
        
        // 异常路径
        List<Map<String, Object>> exceptions = new ArrayList<>();
        exceptions.add(createExceptionPath(
            "参数验证失败",
            "返回验证错误信息，不创建" + rootName
        ));
        exceptions.add(createExceptionPath(
            "持久化失败",
            "回滚事务，返回系统错误"
        ));
        flow.put("exception_paths", exceptions);
        
        // 设计理由
        flow.put("design_rationale", Map.of(
            "为何" + rootName + "是独立聚合", 
                rootName + "拥有独立的生命周期，其状态变更不依赖其他聚合",
            "为何validateCreateRequest归属" + rootName, 
                "验证逻辑与" + rootName + "的业务规则强相关，属于聚合内聚行为"
        ));
        
        return flow;
    }

    private Map<String, Object> generateUpdateFlow(String rootName, 
            Map<String, Object> context, Map<String, Object> aggregate) {
        
        Map<String, Object> flow = new LinkedHashMap<>();
        flow.put("name", "更新" + rootName);
        flow.put("trigger_condition", "用户发起更新" + rootName + "请求");
        flow.put("involved_aggregates", Arrays.asList(rootName));
        flow.put("primary_aggregate", rootName);
        
        // 主成功场景
        List<Map<String, Object>> steps = new ArrayList<>();
        
        steps.add(createFlowStep(
            "加载" + rootName + "聚合",
            rootName + "Repository",
            "repository.findById(id)",
            null,
            null,
            rootName + "必须存在"
        ));
        
        steps.add(createFlowStep(
            "验证更新前置条件",
            rootName + "聚合根",
            rootName + ".validateUpdatePrecondition()",
            null,
            null,
            "当前状态必须允许更新操作"
        ));
        
        steps.add(createFlowStep(
            "执行更新操作",
            rootName + "聚合根",
            rootName + ".update(params)",
            rootName + ".status → UPDATED",
            rootName + "UpdatedEvent",
            null
        ));
        
        flow.put("main_success_scenario", steps);
        
        // 异常路径
        List<Map<String, Object>> exceptions = new ArrayList<>();
        exceptions.add(createExceptionPath(
            rootName + "不存在",
            "返回资源不存在错误"
        ));
        exceptions.add(createExceptionPath(
            "前置条件不满足",
            "返回业务规则违反错误，不执行更新"
        ));
        flow.put("exception_paths", exceptions);
        
        flow.put("design_rationale", Map.of(
            "为何需要前置条件验证", 
                "确保聚合状态一致性，只有特定状态下才允许更新操作"
        ));
        
        return flow;
    }

    private Map<String, Object> generateCrossAggregateFlow(List<Map<String, Object>> contexts) {
        Map<String, Object> flow = new LinkedHashMap<>();
        flow.put("name", "跨聚合协调流程");
        flow.put("trigger_condition", "业务场景涉及多个聚合协作");
        
        List<String> aggregates = new ArrayList<>();
        for (Map<String, Object> ctx : contexts) {
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> aggs = (List<Map<String, Object>>) ctx.getOrDefault("aggregates", Collections.emptyList());
            for (Map<String, Object> agg : aggs) {
                @SuppressWarnings("unchecked")
                Map<String, Object> root = (Map<String, Object>) agg.get("aggregate_root");
                if (root != null) {
                    aggregates.add((String) root.get("name"));
                }
            }
        }
        flow.put("involved_aggregates", aggregates);
        flow.put("primary_aggregate", aggregates.isEmpty() ? "N/A" : aggregates.get(0));
        
        // 主成功场景
        List<Map<String, Object>> steps = new ArrayList<>();
        steps.add(createFlowStep(
            "主聚合执行业务操作",
            "主聚合根",
            "primaryAggregate.execute()",
            "primaryAggregate.status → PROCESSING",
            "DomainEventPublished",
            null
        ));
        steps.add(createFlowStep(
            "通过领域事件通知其他聚合",
            "事件发布器",
            "eventPublisher.publish(event)",
            null,
            null,
            "使用最终一致性模式"
        ));
        steps.add(createFlowStep(
            "其他聚合响应事件",
            "事件订阅者",
            "subscriber.handle(event)",
            "otherAggregate.status → SYNCED",
            null,
            "异步处理，保证最终一致"
        ));
        flow.put("main_success_scenario", steps);
        
        // 异常路径
        List<Map<String, Object>> exceptions = new ArrayList<>();
        exceptions.add(createExceptionPath(
            "事件发布失败",
            "重试机制 + 死信队列处理"
        ));
        exceptions.add(createExceptionPath(
            "下游聚合处理失败",
            "补偿事务或人工介入"
        ));
        flow.put("exception_paths", exceptions);
        
        flow.put("design_rationale", Map.of(
            "为何使用领域事件", 
                "保持聚合边界的独立性，一个事务只修改一个聚合",
            "为何采用最终一致性", 
                "跨聚合操作无法保证强一致性，通过事件驱动实现最终一致"
        ));
        
        return flow;
    }

    private Map<String, Object> createFlowStep(String description, String operationObject,
            String domainBehavior, String stateTransition, String eventTrigger, String constraint) {
        Map<String, Object> step = new LinkedHashMap<>();
        step.put("description", description);
        step.put("operation_object", operationObject);
        step.put("domain_behavior", domainBehavior);
        if (stateTransition != null) {
            step.put("state_transition", stateTransition);
        }
        if (eventTrigger != null) {
            step.put("event_trigger", eventTrigger);
        }
        if (constraint != null) {
            step.put("constraint", constraint);
        }
        return step;
    }

    private Map<String, Object> createExceptionPath(String condition, String compensationBehavior) {
        Map<String, Object> exception = new LinkedHashMap<>();
        exception.put("condition", condition);
        exception.put("compensation_behavior", compensationBehavior);
        return exception;
    }

    private Map<String, Object> createAnalysisMetadata() {
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("phase", "PHASE_TWO_BUSINESS_FLOW");
        metadata.put("status", "AWAITING_VALIDATION");
        metadata.put("constraints", Arrays.asList(
            "本阶段仅描述领域行为语义",
            "禁止输出具体Java类、方法实现、Spring注解",
            "需要通过状态机验证器验证后才能进入阶段三"
        ));
        return metadata;
    }

    private String generateFormattedOutput(List<Map<String, Object>> flows) {
        StringBuilder sb = new StringBuilder();
        sb.append("【核心业务流程输出】\n\n");
        
        for (Map<String, Object> flow : flows) {
            sb.append("## 流程名称：").append(flow.get("name")).append("\n");
            sb.append("触发条件：").append(flow.get("trigger_condition")).append("\n");
            sb.append("涉及聚合：").append(flow.get("involved_aggregates"))
              .append("（主聚合：").append(flow.get("primary_aggregate")).append("）\n\n");
            
            sb.append("### 主成功场景：\n");
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> steps = (List<Map<String, Object>>) flow.get("main_success_scenario");
            int stepNum = 1;
            for (Map<String, Object> step : steps) {
                sb.append(stepNum++).append(". ").append(step.get("description")).append("\n");
                sb.append("   → 操作对象：").append(step.get("operation_object")).append("\n");
                sb.append("   → 领域行为：").append(step.get("domain_behavior")).append("\n");
                if (step.containsKey("state_transition")) {
                    sb.append("   → 状态变迁：").append(step.get("state_transition")).append("\n");
                }
                if (step.containsKey("event_trigger")) {
                    sb.append("   → 事件触发：").append(step.get("event_trigger")).append("\n");
                }
                if (step.containsKey("constraint")) {
                    sb.append("   → 约束校验：").append(step.get("constraint")).append("\n");
                }
                sb.append("\n");
            }
            
            sb.append("### 异常路径：\n");
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> exceptions = (List<Map<String, Object>>) flow.get("exception_paths");
            for (Map<String, Object> ex : exceptions) {
                sb.append("- ").append(ex.get("condition"))
                  .append(" → ").append(ex.get("compensation_behavior")).append("\n");
            }
            
            sb.append("\n### 设计理由：\n");
            @SuppressWarnings("unchecked")
            Map<String, String> rationale = (Map<String, String>) flow.get("design_rationale");
            for (Map.Entry<String, String> entry : rationale.entrySet()) {
                sb.append("- ").append(entry.getKey()).append("：").append(entry.getValue()).append("\n");
            }
            
            sb.append("\n---\n\n");
        }
        
        sb.append("> ⚠️ 本阶段严禁输出：具体Java类、方法实现、Spring注解\n");
        sb.append("> 请确认以上业务流程，确认后说「流程已确认，开始生成代码」+ 提供现有代码片段进入阶段三。\n");
        
        return sb.toString();
    }

    @Override
    protected String getInputSchemaJson() {
        return INPUT_SCHEMA;
    }
}

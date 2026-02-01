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
 * 领域模型生成器 - DDD阶段一工具。
 *
 * <p>基于上下文边界分析结果，生成完整的领域模型草图：
 * <ul>
 * <li>聚合根、实体、值对象定义</li>
 * <li>领域事件定义</li>
 * <li>领域服务定义</li>
 * <li>上下文映射关系</li>
 * </ul>
 *
 * <p>⚠️ 本工具输出仅包含静态结构，禁止输出流程、步骤、状态等动态内容。
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
public class DomainModelGeneratorTool extends AbstractDDDCodeactTool {

    private static final String TOOL_NAME = "domain_model_generator";
    
    private static final String DESCRIPTION = """
            领域模型生成器 - 生成DDD领域模型草图。
            
            输入：上下文边界分析结果（来自context_boundary_analyzer的输出）
            输出：JSON格式的领域模型草图，包含：
            - sub_domains: 子域定义（含类型和划分依据）
            - bounded_contexts: 限界上下文（含聚合、实体、值对象）
            - domain_events: 领域事件定义（含触发时机）
            - domain_services: 领域服务定义（含归属理由）
            - context_mappings: 上下文映射关系
            
            ⚠️ 注意：本阶段仅输出静态结构，禁止输出流程步骤、状态机、方法签名等。
            
            使用场景：DDD阶段一的最终输出，需要用户确认后才能进入阶段二。
            """;

    private static final String INPUT_SCHEMA = """
            {
                "type": "object",
                "properties": {
                    "context_analysis": {
                        "type": "object",
                        "description": "上下文边界分析器的输出结果"
                    },
                    "original_requirement": {
                        "type": "string",
                        "description": "原始需求文本，用于交叉验证"
                    }
                },
                "required": ["context_analysis"]
            }
            """;

    public DomainModelGeneratorTool() {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA);
    }

    @Override
    public DDDPhase getPhase() {
        return DDDPhase.PHASE_ONE_DOMAIN_MODELING;
    }

    @Override
    protected String doExecute(Map<String, Object> params, ToolContext toolContext) {
        @SuppressWarnings("unchecked")
        Map<String, Object> contextAnalysis = (Map<String, Object>) params.get("context_analysis");
        
        if (contextAnalysis == null) {
            return buildErrorResponse("context_analysis不能为空");
        }

        String originalRequirement = (String) params.getOrDefault("original_requirement", "");

        logger.info("DomainModelGeneratorTool#doExecute 生成领域模型");

        Map<String, Object> result = generateDomainModel(contextAnalysis, originalRequirement);
        
        return buildSuccessResponse(result);
    }

    private Map<String, Object> generateDomainModel(Map<String, Object> analysis, String requirement) {
        Map<String, Object> model = new LinkedHashMap<>();
        
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> contexts = (List<Map<String, Object>>) 
            analysis.getOrDefault("bounded_contexts", Collections.emptyList());
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> aggregateSuggestions = (List<Map<String, Object>>) 
            analysis.getOrDefault("aggregate_suggestions", Collections.emptyList());
        
        // 1. 生成子域定义
        List<Map<String, Object>> subDomains = generateSubDomains(contexts);
        model.put("sub_domains", subDomains);
        
        // 2. 生成限界上下文（含完整聚合结构）
        List<Map<String, Object>> boundedContexts = generateBoundedContexts(contexts, aggregateSuggestions);
        model.put("bounded_contexts", boundedContexts);
        
        // 3. 生成领域事件
        List<Map<String, Object>> domainEvents = generateDomainEvents(boundedContexts);
        model.put("domain_events", domainEvents);
        
        // 4. 生成领域服务
        List<Map<String, Object>> domainServices = generateDomainServices(boundedContexts);
        model.put("domain_services", domainServices);
        
        // 5. 生成上下文映射
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> mappings = (List<Map<String, Object>>) 
            analysis.getOrDefault("context_relationships", Collections.emptyList());
        model.put("context_mappings", mappings);
        
        // 6. 添加模型元数据
        model.put("model_metadata", createModelMetadata());
        
        // 7. 添加格式化的文本输出（用于用户确认）
        model.put("formatted_output", generateFormattedOutput(model));
        
        return model;
    }

    private List<Map<String, Object>> generateSubDomains(List<Map<String, Object>> contexts) {
        List<Map<String, Object>> subDomains = new ArrayList<>();
        
        for (Map<String, Object> context : contexts) {
            Map<String, Object> subDomain = new LinkedHashMap<>();
            String contextName = (String) context.get("name");
            String subDomainType = (String) context.getOrDefault("sub_domain_type", "SUPPORTING");
            
            subDomain.put("name", contextName.replace("Context", "Domain"));
            subDomain.put("type", subDomainType);
            subDomain.put("type_chinese", getSubDomainTypeChinese(subDomainType));
            subDomain.put("justification", context.get("justification"));
            
            subDomains.add(subDomain);
        }
        
        return subDomains;
    }

    private String getSubDomainTypeChinese(String type) {
        switch (type) {
            case "CORE": return "核心域";
            case "SUPPORTING": return "支撑域";
            case "GENERIC": return "通用域";
            default: return "未知类型";
        }
    }

    private List<Map<String, Object>> generateBoundedContexts(
            List<Map<String, Object>> contexts,
            List<Map<String, Object>> aggregateSuggestions) {
        
        List<Map<String, Object>> boundedContexts = new ArrayList<>();
        
        // 创建聚合建议的快速查找Map
        Map<String, Map<String, Object>> suggestionMap = new HashMap<>();
        for (Map<String, Object> suggestion : aggregateSuggestions) {
            String contextName = (String) suggestion.get("context");
            suggestionMap.put(contextName, suggestion);
        }
        
        for (Map<String, Object> context : contexts) {
            Map<String, Object> bc = new LinkedHashMap<>();
            String contextName = (String) context.get("name");
            
            bc.put("name", contextName);
            bc.put("chinese_name", context.get("chinese_name"));
            bc.put("sub_domain", contextName.replace("Context", "Domain"));
            
            // 生成聚合
            List<Map<String, Object>> aggregates = new ArrayList<>();
            Map<String, Object> suggestion = suggestionMap.get(contextName);
            
            if (suggestion != null) {
                Map<String, Object> aggregate = generateAggregate(suggestion, context);
                aggregates.add(aggregate);
            }
            
            bc.put("aggregates", aggregates);
            boundedContexts.add(bc);
        }
        
        return boundedContexts;
    }

    private Map<String, Object> generateAggregate(Map<String, Object> suggestion, Map<String, Object> context) {
        Map<String, Object> aggregate = new LinkedHashMap<>();
        
        String aggregateRoot = (String) suggestion.get("aggregate_root");
        aggregate.put("aggregate_root", createAggregateRoot(aggregateRoot));
        aggregate.put("justification", suggestion.get("justification"));
        
        // 生成实体列表
        @SuppressWarnings("unchecked")
        List<String> entityNames = (List<String>) suggestion.getOrDefault("entities", Collections.emptyList());
        List<Map<String, Object>> entities = new ArrayList<>();
        for (String entityName : entityNames) {
            entities.add(createEntity(entityName));
        }
        aggregate.put("entities", entities);
        
        // 生成值对象列表
        aggregate.put("value_objects", createValueObjects(aggregateRoot));
        
        return aggregate;
    }

    private Map<String, Object> createAggregateRoot(String name) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("name", name);
        root.put("id_property", name.toLowerCase() + "Id");
        root.put("id_type", "Long");
        root.put("properties", Arrays.asList(
            createProperty("id", "Long", "唯一标识"),
            createProperty("status", "String", "状态"),
            createProperty("createdAt", "LocalDateTime", "创建时间"),
            createProperty("updatedAt", "LocalDateTime", "更新时间")
        ));
        return root;
    }

    private Map<String, Object> createEntity(String name) {
        Map<String, Object> entity = new LinkedHashMap<>();
        entity.put("name", name);
        entity.put("id_property", name.toLowerCase() + "Id");
        entity.put("properties", Arrays.asList(
            createProperty("id", "Long", "唯一标识")
        ));
        return entity;
    }

    private List<Map<String, Object>> createValueObjects(String aggregateRoot) {
        List<Map<String, Object>> valueObjects = new ArrayList<>();
        
        // 根据聚合根类型创建常见值对象
        if (aggregateRoot.contains("订单") || aggregateRoot.equals("Order")) {
            valueObjects.add(createValueObject("金额", "Money", 
                Arrays.asList("amount", "currency"), 
                "金额是不可变的，相同金额和币种的Money对象相等"));
            valueObjects.add(createValueObject("收货地址", "Address", 
                Arrays.asList("province", "city", "district", "detail"), 
                "地址是不可变的组合值"));
        } else {
            valueObjects.add(createValueObject("状态", aggregateRoot + "Status", 
                Arrays.asList("code", "name"), 
                "状态是枚举值对象"));
        }
        
        return valueObjects;
    }

    private Map<String, Object> createValueObject(String chineseName, String name, 
            List<String> properties, String immutabilityFeature) {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("name", name);
        vo.put("chinese_name", chineseName);
        vo.put("properties", properties);
        vo.put("immutability_feature", immutabilityFeature);
        return vo;
    }

    private Map<String, String> createProperty(String name, String type, String description) {
        Map<String, String> prop = new LinkedHashMap<>();
        prop.put("name", name);
        prop.put("type", type);
        prop.put("description", description);
        return prop;
    }

    private List<Map<String, Object>> generateDomainEvents(List<Map<String, Object>> boundedContexts) {
        List<Map<String, Object>> events = new ArrayList<>();
        
        for (Map<String, Object> context : boundedContexts) {
            String contextName = (String) context.get("name");
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> aggregates = (List<Map<String, Object>>) 
                context.getOrDefault("aggregates", Collections.emptyList());
            
            for (Map<String, Object> aggregate : aggregates) {
                @SuppressWarnings("unchecked")
                Map<String, Object> root = (Map<String, Object>) aggregate.get("aggregate_root");
                if (root != null) {
                    String rootName = (String) root.get("name");
                    
                    // 为每个聚合根生成常见事件
                    events.add(createDomainEvent(rootName + "CreatedEvent", 
                        contextName, rootName + "创建后", "聚合根创建完成时触发"));
                    events.add(createDomainEvent(rootName + "UpdatedEvent", 
                        contextName, rootName + "更新后", "聚合根状态变更时触发"));
                }
            }
        }
        
        return events;
    }

    private Map<String, Object> createDomainEvent(String name, String context, 
            String triggerTiming, String description) {
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("name", name);
        event.put("context", context);
        event.put("trigger_timing", triggerTiming);
        event.put("description", description);
        return event;
    }

    private List<Map<String, Object>> generateDomainServices(List<Map<String, Object>> boundedContexts) {
        List<Map<String, Object>> services = new ArrayList<>();
        
        // 如果有多个上下文，添加跨上下文协调服务
        if (boundedContexts.size() > 1) {
            Map<String, Object> service = new LinkedHashMap<>();
            service.put("name", "CrossContextCoordinationService");
            service.put("chinese_name", "跨上下文协调服务");
            service.put("justification", "该服务协调多个上下文间的业务流程，不能归属到单一聚合，因为它涉及跨聚合的事务协调");
            service.put("involved_contexts", boundedContexts.stream()
                .map(c -> c.get("name"))
                .toList());
            services.add(service);
        }
        
        return services;
    }

    private Map<String, Object> createModelMetadata() {
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("version", "1.0");
        metadata.put("phase", "PHASE_ONE_DOMAIN_MODELING");
        metadata.put("status", "AWAITING_CONFIRMATION");
        metadata.put("constraints", Arrays.asList(
            "本阶段仅包含静态结构定义",
            "禁止输出流程步骤、状态机、方法签名",
            "需要用户确认后才能进入阶段二"
        ));
        return metadata;
    }

    private String generateFormattedOutput(Map<String, Object> model) {
        StringBuilder sb = new StringBuilder();
        sb.append("【领域模型输出】\n\n");
        
        // 输出子域
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> subDomains = (List<Map<String, Object>>) model.get("sub_domains");
        for (Map<String, Object> sd : subDomains) {
            sb.append("## ").append(sd.get("type_chinese")).append("：").append(sd.get("name")).append("\n");
            sb.append("划分依据：").append(sd.get("justification")).append("\n\n");
        }
        
        // 输出限界上下文和聚合
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> contexts = (List<Map<String, Object>>) model.get("bounded_contexts");
        for (Map<String, Object> ctx : contexts) {
            sb.append("### Bounded Context: ").append(ctx.get("name")).append("\n");
            
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> aggregates = (List<Map<String, Object>>) ctx.get("aggregates");
            for (Map<String, Object> agg : aggregates) {
                @SuppressWarnings("unchecked")
                Map<String, Object> root = (Map<String, Object>) agg.get("aggregate_root");
                sb.append("  聚合根: ").append(root.get("name")).append("\n");
                sb.append("  划分理由: ").append(agg.get("justification")).append("\n");
                
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> entities = (List<Map<String, Object>>) agg.get("entities");
                if (!entities.isEmpty()) {
                    sb.append("  实体: ");
                    for (Map<String, Object> e : entities) {
                        sb.append(e.get("name")).append("(ID: ").append(e.get("id_property")).append("), ");
                    }
                    sb.append("\n");
                }
                
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> vos = (List<Map<String, Object>>) agg.get("value_objects");
                if (!vos.isEmpty()) {
                    sb.append("  值对象: ");
                    for (Map<String, Object> vo : vos) {
                        sb.append(vo.get("name")).append("(").append(vo.get("immutability_feature")).append("), ");
                    }
                    sb.append("\n");
                }
            }
            sb.append("\n");
        }
        
        // 输出领域事件
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> events = (List<Map<String, Object>>) model.get("domain_events");
        if (!events.isEmpty()) {
            sb.append("### 领域事件:\n");
            for (Map<String, Object> event : events) {
                sb.append("  - ").append(event.get("name"))
                  .append(" (触发时机: ").append(event.get("trigger_timing")).append(")\n");
            }
            sb.append("\n");
        }
        
        // 输出领域服务
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> services = (List<Map<String, Object>>) model.get("domain_services");
        if (!services.isEmpty()) {
            sb.append("### 领域服务:\n");
            for (Map<String, Object> svc : services) {
                sb.append("  - ").append(svc.get("name"))
                  .append(" (理由: ").append(svc.get("justification")).append(")\n");
            }
            sb.append("\n");
        }
        
        sb.append("\n> ⚠️ 本阶段严禁输出：流程步骤、状态机、方法签名、任何代码片段\n");
        sb.append("> 请确认以上领域模型，确认后说「模型已确认」进入阶段二。\n");
        
        return sb.toString();
    }

    @Override
    protected String getInputSchemaJson() {
        return INPUT_SCHEMA;
    }
}

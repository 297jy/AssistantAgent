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
 * 上下文边界分析器 - DDD阶段一工具。
 *
 * <p>基于需求拆解结果，分析并建议：
 * <ul>
 * <li>候选Bounded Context列表</li>
 * <li>聚合划分建议</li>
 * <li>上下文间的关系类型</li>
 * </ul>
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
public class ContextBoundaryAnalyzerTool extends AbstractDDDCodeactTool {

    private static final String TOOL_NAME = "context_boundary_analyzer";
    
    private static final String DESCRIPTION = """
            上下文边界分析器 - 分析并建议Bounded Context划分。
            
            输入：需求拆解结果（来自requirement_analyzer的输出）
            输出：JSON格式的分析结果，包含：
            - bounded_contexts: 候选限界上下文列表
            - aggregate_suggestions: 聚合划分建议
            - context_relationships: 上下文间关系
            
            使用场景：DDD阶段一的聚合设计步骤。
            """;

    private static final String INPUT_SCHEMA = """
            {
                "type": "object",
                "properties": {
                    "requirement_analysis": {
                        "type": "object",
                        "description": "需求拆解器的输出结果",
                        "properties": {
                            "actors": {"type": "array", "items": {"type": "string"}},
                            "scenarios": {"type": "array"},
                            "nouns": {"type": "array"},
                            "verbs": {"type": "array"},
                            "rules": {"type": "array", "items": {"type": "string"}}
                        }
                    },
                    "existing_contexts": {
                        "type": "array",
                        "items": {"type": "string"},
                        "description": "可选的已存在上下文名称列表"
                    }
                },
                "required": ["requirement_analysis"]
            }
            """;

    public ContextBoundaryAnalyzerTool() {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA);
    }

    @Override
    public DDDPhase getPhase() {
        return DDDPhase.PHASE_ONE_DOMAIN_MODELING;
    }

    @Override
    protected String doExecute(Map<String, Object> params, ToolContext toolContext) {
        @SuppressWarnings("unchecked")
        Map<String, Object> requirementAnalysis = (Map<String, Object>) params.get("requirement_analysis");
        
        if (requirementAnalysis == null) {
            return buildErrorResponse("requirement_analysis不能为空");
        }

        @SuppressWarnings("unchecked")
        List<String> existingContexts = (List<String>) params.getOrDefault("existing_contexts", Collections.emptyList());

        logger.info("ContextBoundaryAnalyzerTool#doExecute 分析上下文边界");

        Map<String, Object> result = analyzeContextBoundaries(requirementAnalysis, existingContexts);
        
        return buildSuccessResponse(result);
    }

    private Map<String, Object> analyzeContextBoundaries(Map<String, Object> analysis, List<String> existingContexts) {
        Map<String, Object> result = new LinkedHashMap<>();
        
        // 提取分析数据
        @SuppressWarnings("unchecked")
        List<Map<String, String>> nouns = (List<Map<String, String>>) analysis.getOrDefault("nouns", Collections.emptyList());
        @SuppressWarnings("unchecked")
        List<Map<String, String>> verbs = (List<Map<String, String>>) analysis.getOrDefault("verbs", Collections.emptyList());
        @SuppressWarnings("unchecked")
        List<Map<String, String>> scenarios = (List<Map<String, String>>) analysis.getOrDefault("scenarios", Collections.emptyList());
        
        // 1. 分析候选限界上下文
        List<Map<String, Object>> boundedContexts = inferBoundedContexts(nouns, verbs, scenarios);
        result.put("bounded_contexts", boundedContexts);
        
        // 2. 分析聚合划分建议
        List<Map<String, Object>> aggregateSuggestions = inferAggregateSuggestions(nouns, boundedContexts);
        result.put("aggregate_suggestions", aggregateSuggestions);
        
        // 3. 分析上下文间关系
        List<Map<String, Object>> contextRelationships = inferContextRelationships(boundedContexts);
        result.put("context_relationships", contextRelationships);
        
        // 4. 添加分析说明
        result.put("analysis_principles", Arrays.asList(
            "业务内聚性：同一上下文内的概念应该具有高度业务相关性",
            "事务一致性：一个事务应该只修改一个聚合",
            "领域语言一致性：同一上下文内应该使用统一的领域语言",
            "团队边界：上下文划分应该考虑团队组织结构"
        ));
        
        return result;
    }

    private List<Map<String, Object>> inferBoundedContexts(
            List<Map<String, String>> nouns, 
            List<Map<String, String>> verbs,
            List<Map<String, String>> scenarios) {
        
        List<Map<String, Object>> contexts = new ArrayList<>();
        
        // 基于名词聚类推断上下文（简化逻辑）
        Map<String, List<String>> contextGroups = groupNounsByDomain(nouns);
        
        for (Map.Entry<String, List<String>> entry : contextGroups.entrySet()) {
            Map<String, Object> context = new LinkedHashMap<>();
            context.put("name", entry.getKey() + "Context");
            context.put("chinese_name", entry.getKey() + "上下文");
            context.put("core_concepts", entry.getValue());
            context.put("sub_domain_type", inferSubDomainType(entry.getKey()));
            context.put("justification", generateContextJustification(entry.getKey(), entry.getValue()));
            contexts.add(context);
        }
        
        return contexts;
    }

    private Map<String, List<String>> groupNounsByDomain(List<Map<String, String>> nouns) {
        Map<String, List<String>> groups = new LinkedHashMap<>();
        
        // 预定义的领域分组规则（实际应用中应该用更智能的方式）
        Map<String, List<String>> domainKeywords = new LinkedHashMap<>();
        domainKeywords.put("订单", Arrays.asList("订单", "订单项", "购物车"));
        domainKeywords.put("商品", Arrays.asList("商品", "库存", "价格", "分类"));
        domainKeywords.put("用户", Arrays.asList("用户", "账户", "地址", "会员"));
        domainKeywords.put("支付", Arrays.asList("支付", "退款", "账单"));
        
        for (Map<String, String> noun : nouns) {
            String nounName = noun.get("name");
            boolean grouped = false;
            
            for (Map.Entry<String, List<String>> domain : domainKeywords.entrySet()) {
                if (domain.getValue().contains(nounName)) {
                    groups.computeIfAbsent(domain.getKey(), k -> new ArrayList<>()).add(nounName);
                    grouped = true;
                    break;
                }
            }
            
            // 未分组的放入"核心业务"
            if (!grouped) {
                groups.computeIfAbsent("核心业务", k -> new ArrayList<>()).add(nounName);
            }
        }
        
        return groups;
    }

    private String inferSubDomainType(String contextName) {
        // 核心域判断
        if (contextName.contains("订单") || contextName.contains("核心")) {
            return "CORE";
        }
        // 支撑域判断
        if (contextName.contains("用户") || contextName.contains("商品")) {
            return "SUPPORTING";
        }
        // 通用域
        return "GENERIC";
    }

    private String generateContextJustification(String contextName, List<String> concepts) {
        return String.format(
            "【%s上下文】划分依据：这些概念（%s）具有高度业务内聚性，共同服务于%s管理的核心业务目标，" +
            "且这些概念的生命周期和变更频率相似。",
            contextName,
            String.join("、", concepts),
            contextName
        );
    }

    private List<Map<String, Object>> inferAggregateSuggestions(
            List<Map<String, String>> nouns,
            List<Map<String, Object>> boundedContexts) {
        
        List<Map<String, Object>> suggestions = new ArrayList<>();
        
        for (Map<String, Object> context : boundedContexts) {
            @SuppressWarnings("unchecked")
            List<String> concepts = (List<String>) context.get("core_concepts");
            String contextName = (String) context.get("name");
            
            if (concepts != null && !concepts.isEmpty()) {
                // 选择第一个概念作为聚合根候选
                String aggregateRoot = concepts.get(0);
                
                Map<String, Object> suggestion = new LinkedHashMap<>();
                suggestion.put("context", contextName);
                suggestion.put("aggregate_root", aggregateRoot);
                suggestion.put("entities", concepts.size() > 1 ? concepts.subList(1, concepts.size()) : Collections.emptyList());
                suggestion.put("justification", String.format(
                    "【聚合划分理由】%s作为聚合根，因为它是该上下文的核心概念，其他实体的生命周期由其控制。" +
                    "遵循「一个事务只修改一个聚合」原则。",
                    aggregateRoot
                ));
                suggestion.put("transaction_boundary", "单一聚合事务边界");
                suggestions.add(suggestion);
            }
        }
        
        return suggestions;
    }

    private List<Map<String, Object>> inferContextRelationships(List<Map<String, Object>> contexts) {
        List<Map<String, Object>> relationships = new ArrayList<>();
        
        // 简化逻辑：相邻上下文建立关系
        for (int i = 0; i < contexts.size(); i++) {
            for (int j = i + 1; j < contexts.size(); j++) {
                String source = (String) contexts.get(i).get("name");
                String target = (String) contexts.get(j).get("name");
                
                Map<String, Object> relationship = new LinkedHashMap<>();
                relationship.put("source_context", source);
                relationship.put("target_context", target);
                relationship.put("relationship_type", inferRelationshipType(source, target));
                relationship.put("collaboration_method", "通过领域事件进行异步通信");
                relationships.add(relationship);
            }
        }
        
        return relationships;
    }

    private String inferRelationshipType(String source, String target) {
        // 简化的关系类型推断
        if (source.contains("订单") && target.contains("支付")) {
            return "CUSTOMER_SUPPLIER";
        }
        if (source.contains("订单") && target.contains("商品")) {
            return "CONFORMIST";
        }
        return "SHARED_KERNEL";
    }

    @Override
    protected String getInputSchemaJson() {
        return INPUT_SCHEMA;
    }
}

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
 * 需求拆解器 - DDD阶段一工具。
 *
 * <p>从原始需求文本中提取：
 * <ul>
 * <li>actors - 参与者/用户角色</li>
 * <li>scenarios - 业务场景</li>
 * <li>nouns - 名词（潜在实体/值对象）</li>
 * <li>verbs - 动词（潜在行为/命令）</li>
 * <li>rules - 业务规则</li>
 * </ul>
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
public class RequirementAnalyzerTool extends AbstractDDDCodeactTool {

    private static final String TOOL_NAME = "requirement_analyzer";
    
    private static final String DESCRIPTION = """
            需求拆解器 - 从原始需求文本中提取领域概念。
            
            输入：原始需求描述文本
            输出：JSON格式的拆解结果，包含：
            - actors: 参与者/用户角色列表
            - scenarios: 业务场景列表
            - nouns: 名词列表（潜在的实体和值对象）
            - verbs: 动词列表（潜在的领域行为）
            - rules: 业务规则列表
            
            使用场景：DDD阶段一的第一步，为后续领域建模准备输入。
            """;

    private static final String INPUT_SCHEMA = """
            {
                "type": "object",
                "properties": {
                    "requirement_text": {
                        "type": "string",
                        "description": "原始需求描述文本"
                    },
                    "domain_hints": {
                        "type": "array",
                        "items": {"type": "string"},
                        "description": "可选的领域提示，帮助更准确地识别领域概念"
                    }
                },
                "required": ["requirement_text"]
            }
            """;

    public RequirementAnalyzerTool() {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA);
    }

    @Override
    public DDDPhase getPhase() {
        return DDDPhase.PHASE_ONE_DOMAIN_MODELING;
    }

    @Override
    protected String doExecute(Map<String, Object> params, ToolContext toolContext) {
        String requirementText = (String) params.get("requirement_text");
        if (requirementText == null || requirementText.isBlank()) {
            return buildErrorResponse("requirement_text不能为空");
        }

        @SuppressWarnings("unchecked")
        List<String> domainHints = (List<String>) params.getOrDefault("domain_hints", Collections.emptyList());

        logger.info("RequirementAnalyzerTool#doExecute 分析需求文本, length={}", requirementText.length());

        // 这里使用简单的文本分析逻辑，实际场景中可以接入LLM增强
        Map<String, Object> result = analyzeRequirement(requirementText, domainHints);
        
        return buildSuccessResponse(result);
    }

    /**
     * 分析需求文本，提取领域概念。
     * 
     * <p>注意：这是一个简化实现，实际应用中应该接入LLM进行更精准的分析。
     */
    private Map<String, Object> analyzeRequirement(String text, List<String> hints) {
        Map<String, Object> result = new LinkedHashMap<>();
        
        // 提取参与者（简化逻辑：查找"用户"、"管理员"等关键词）
        List<String> actors = extractActors(text);
        result.put("actors", actors);
        
        // 提取场景（简化逻辑：按句子分割，查找动词短语）
        List<Map<String, String>> scenarios = extractScenarios(text);
        result.put("scenarios", scenarios);
        
        // 提取名词（潜在实体/值对象）
        List<Map<String, String>> nouns = extractNouns(text, hints);
        result.put("nouns", nouns);
        
        // 提取动词（潜在行为）
        List<Map<String, String>> verbs = extractVerbs(text);
        result.put("verbs", verbs);
        
        // 提取业务规则
        List<String> rules = extractRules(text);
        result.put("rules", rules);
        
        // 添加分析说明
        result.put("analysis_notes", "本分析结果为初步提取，需要结合业务专家知识进一步确认");
        
        return result;
    }

    private List<String> extractActors(String text) {
        List<String> actors = new ArrayList<>();
        String[] actorKeywords = {"用户", "管理员", "系统", "客户", "操作员", "审批人", "负责人", "角色"};
        
        for (String keyword : actorKeywords) {
            if (text.contains(keyword)) {
                actors.add(keyword);
            }
        }
        
        // 如果没找到，添加默认用户
        if (actors.isEmpty()) {
            actors.add("系统用户");
        }
        
        return actors;
    }

    private List<Map<String, String>> extractScenarios(String text) {
        List<Map<String, String>> scenarios = new ArrayList<>();
        
        // 按常见分隔符分割
        String[] sentences = text.split("[。；;\\n]+");
        
        for (String sentence : sentences) {
            sentence = sentence.trim();
            if (sentence.length() > 5 && containsVerb(sentence)) {
                Map<String, String> scenario = new LinkedHashMap<>();
                scenario.put("description", sentence);
                scenario.put("type", inferScenarioType(sentence));
                scenarios.add(scenario);
            }
        }
        
        return scenarios;
    }

    private List<Map<String, String>> extractNouns(String text, List<String> hints) {
        List<Map<String, String>> nouns = new ArrayList<>();
        Set<String> found = new HashSet<>();
        
        // 添加领域提示中的名词
        for (String hint : hints) {
            if (!found.contains(hint)) {
                Map<String, String> noun = new LinkedHashMap<>();
                noun.put("name", hint);
                noun.put("type", "HINT_PROVIDED");
                nouns.add(noun);
                found.add(hint);
            }
        }
        
        // 简单的名词提取（实际应用中需要NLP或LLM）
        String[] commonNouns = {"订单", "商品", "用户", "账户", "支付", "地址", "库存", 
                               "价格", "数量", "状态", "时间", "记录", "流程", "规则"};
        
        for (String noun : commonNouns) {
            if (text.contains(noun) && !found.contains(noun)) {
                Map<String, String> nounMap = new LinkedHashMap<>();
                nounMap.put("name", noun);
                nounMap.put("type", inferNounType(noun));
                nouns.add(nounMap);
                found.add(noun);
            }
        }
        
        return nouns;
    }

    private List<Map<String, String>> extractVerbs(String text) {
        List<Map<String, String>> verbs = new ArrayList<>();
        Set<String> found = new HashSet<>();
        
        String[] commonVerbs = {"创建", "修改", "删除", "查询", "审批", "提交", "取消",
                               "支付", "退款", "发货", "签收", "评价", "计算", "验证"};
        
        for (String verb : commonVerbs) {
            if (text.contains(verb) && !found.contains(verb)) {
                Map<String, String> verbMap = new LinkedHashMap<>();
                verbMap.put("name", verb);
                verbMap.put("type", inferVerbType(verb));
                verbs.add(verbMap);
                found.add(verb);
            }
        }
        
        return verbs;
    }

    private List<String> extractRules(String text) {
        List<String> rules = new ArrayList<>();
        
        // 查找包含规则关键词的句子
        String[] sentences = text.split("[。；;\\n]+");
        String[] ruleKeywords = {"必须", "不能", "只能", "至少", "最多", "如果", "当", "规则"};
        
        for (String sentence : sentences) {
            for (String keyword : ruleKeywords) {
                if (sentence.contains(keyword)) {
                    rules.add(sentence.trim());
                    break;
                }
            }
        }
        
        return rules;
    }

    private boolean containsVerb(String sentence) {
        String[] verbs = {"创建", "修改", "删除", "查询", "提交", "审批", "执行", "处理", "管理"};
        for (String verb : verbs) {
            if (sentence.contains(verb)) {
                return true;
            }
        }
        return false;
    }

    private String inferScenarioType(String sentence) {
        if (sentence.contains("查询") || sentence.contains("查看")) {
            return "QUERY";
        } else if (sentence.contains("创建") || sentence.contains("新增")) {
            return "COMMAND_CREATE";
        } else if (sentence.contains("修改") || sentence.contains("更新")) {
            return "COMMAND_UPDATE";
        } else if (sentence.contains("删除") || sentence.contains("取消")) {
            return "COMMAND_DELETE";
        }
        return "COMMAND";
    }

    private String inferNounType(String noun) {
        // 值对象候选：通常是描述性的、不可变的
        String[] valueObjectCandidates = {"地址", "价格", "时间", "数量", "状态"};
        for (String vo : valueObjectCandidates) {
            if (noun.equals(vo)) {
                return "VALUE_OBJECT_CANDIDATE";
            }
        }
        return "ENTITY_CANDIDATE";
    }

    private String inferVerbType(String verb) {
        String[] commands = {"创建", "修改", "删除", "提交", "审批", "支付", "取消"};
        for (String cmd : commands) {
            if (verb.equals(cmd)) {
                return "COMMAND";
            }
        }
        return "QUERY";
    }

    @Override
    protected String getInputSchemaJson() {
        return INPUT_SCHEMA;
    }
}

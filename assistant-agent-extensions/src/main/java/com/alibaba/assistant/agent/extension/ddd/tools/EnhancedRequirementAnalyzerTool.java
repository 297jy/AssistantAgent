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

import com.alibaba.assistant.agent.extension.ddd.analyzer.model.DomainComponentSemantics;
import com.alibaba.assistant.agent.extension.ddd.store.DomainKnowledgeStore;
import com.alibaba.assistant.agent.extension.ddd.store.model.DomainComponentMatch;
import org.springframework.ai.chat.model.ToolContext;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 增强版需求拆解器 - 支持检索现有领域模型。
 *
 * <p>在原有需求分析基础上，增加了从向量数据库检索相似领域组件的能力，
 * 帮助识别哪些概念可以复用现有代码。
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
public class EnhancedRequirementAnalyzerTool extends AbstractDDDCodeactTool {

    private static final String TOOL_NAME = "enhanced_requirement_analyzer";
    
    private static final String DESCRIPTION = """
            增强版需求拆解器 - 从原始需求文本中提取领域概念，并检索现有代码库中的相关组件。
            
            输入：
            - requirement_text: 原始需求描述文本（必填）
            - project_id: 项目ID，用于检索该项目现有的领域模型（可选）
            - domain_hints: 可选的领域提示
            
            输出：JSON格式的拆解结果，包含：
            - actors: 参与者/用户角色列表
            - scenarios: 业务场景列表
            - nouns: 名词列表（潜在的实体和值对象）
            - verbs: 动词列表（潜在的领域行为）
            - rules: 业务规则列表
            - existing_concepts: 在现有代码库中找到的相关概念（如果指定了project_id）
            - reuse_suggestions: 复用建议
            
            使用场景：DDD阶段一的第一步，支持在现有项目基础上增量建模。
            """;

    private static final String INPUT_SCHEMA = """
            {
                "type": "object",
                "properties": {
                    "requirement_text": {
                        "type": "string",
                        "description": "原始需求描述文本"
                    },
                    "project_id": {
                        "type": "string",
                        "description": "项目ID，用于检索该项目现有的领域模型"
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

    private final DomainKnowledgeStore knowledgeStore;

    public EnhancedRequirementAnalyzerTool(DomainKnowledgeStore knowledgeStore) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA);
        this.knowledgeStore = knowledgeStore;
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

        String projectId = (String) params.get("project_id");
        
        @SuppressWarnings("unchecked")
        List<String> domainHints = (List<String>) params.getOrDefault("domain_hints", Collections.emptyList());

        logger.info("EnhancedRequirementAnalyzerTool#doExecute 分析需求文本, length={}, projectId={}", 
                requirementText.length(), projectId);

        // 基础需求分析
        Map<String, Object> result = analyzeRequirement(requirementText, domainHints);
        
        // 如果指定了项目ID，检索现有领域模型
        if (projectId != null && !projectId.isBlank() && knowledgeStore != null) {
            enrichWithExistingConcepts(result, requirementText, projectId);
        }
        
        return buildSuccessResponse(result);
    }

    /**
     * 分析需求文本，提取领域概念。
     */
    private Map<String, Object> analyzeRequirement(String text, List<String> hints) {
        Map<String, Object> result = new LinkedHashMap<>();
        
        // 提取参与者
        List<String> actors = extractActors(text);
        result.put("actors", actors);
        
        // 提取场景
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
        
        result.put("analysis_notes", "本分析结果为初步提取，需要结合业务专家知识进一步确认");
        
        return result;
    }

    /**
     * 使用现有领域知识丰富分析结果
     */
    private void enrichWithExistingConcepts(Map<String, Object> result, String requirementText, String projectId) {
        List<Map<String, Object>> existingConcepts = new ArrayList<>();
        List<String> reuseSuggestions = new ArrayList<>();
        
        // 从提取的名词中检索相似组件
        @SuppressWarnings("unchecked")
        List<Map<String, String>> nouns = (List<Map<String, String>>) result.get("nouns");
        
        for (Map<String, String> noun : nouns) {
            String nounName = noun.get("name");
            
            // 检索相似组件
            List<DomainComponentMatch> matches = knowledgeStore.searchByDescription(nounName, projectId, 3);
            
            if (!matches.isEmpty()) {
                DomainComponentMatch bestMatch = matches.get(0);
                
                Map<String, Object> existingConcept = new LinkedHashMap<>();
                existingConcept.put("searched_term", nounName);
                existingConcept.put("matched_component", bestMatch.getSemantics().getClassName());
                existingConcept.put("component_type", bestMatch.getSemantics().getType() != null 
                        ? bestMatch.getSemantics().getType().getChineseName() : "未知");
                existingConcept.put("similarity_score", String.format("%.2f", bestMatch.getSimilarityScore()));
                existingConcept.put("suggested_action", bestMatch.getSuggestedAction().getLabel());
                existingConcept.put("business_description", bestMatch.getSemantics().getBusinessDescription());
                
                existingConcepts.add(existingConcept);
                
                // 生成复用建议
                if (bestMatch.getSimilarityScore() >= 0.8) {
                    reuseSuggestions.add(String.format(
                            "【复用】'%s' 与现有组件 '%s' 高度相似（%.0f%%），建议直接复用",
                            nounName, bestMatch.getSemantics().getClassName(), bestMatch.getSimilarityScore() * 100));
                } else if (bestMatch.getSimilarityScore() >= 0.6) {
                    reuseSuggestions.add(String.format(
                            "【扩展】'%s' 与现有组件 '%s' 相关（%.0f%%），建议在此基础上扩展",
                            nounName, bestMatch.getSemantics().getClassName(), bestMatch.getSimilarityScore() * 100));
                }
            }
        }
        
        // 用整个需求文本再做一次整体检索
        List<DomainComponentMatch> overallMatches = knowledgeStore.searchByRequirement(requirementText, projectId, 5);
        
        if (!overallMatches.isEmpty()) {
            List<Map<String, Object>> relatedComponents = new ArrayList<>();
            for (DomainComponentMatch match : overallMatches) {
                // 避免重复
                boolean alreadyFound = existingConcepts.stream()
                        .anyMatch(ec -> ec.get("matched_component").equals(match.getSemantics().getClassName()));
                
                if (!alreadyFound) {
                    Map<String, Object> related = new LinkedHashMap<>();
                    related.put("component_name", match.getSemantics().getClassName());
                    related.put("component_type", match.getSemantics().getType() != null 
                            ? match.getSemantics().getType().getChineseName() : "未知");
                    related.put("domain_context", match.getSemantics().getDomainContext());
                    related.put("similarity_score", String.format("%.2f", match.getSimilarityScore()));
                    related.put("relevance", "通过需求整体语义匹配");
                    relatedComponents.add(related);
                }
            }
            
            if (!relatedComponents.isEmpty()) {
                result.put("overall_related_components", relatedComponents);
            }
        }
        
        result.put("existing_concepts", existingConcepts);
        result.put("reuse_suggestions", reuseSuggestions);
        
        // 生成总结
        if (!existingConcepts.isEmpty()) {
            result.put("existing_model_summary", String.format(
                    "在项目 '%s' 中找到 %d 个相关的现有领域组件，建议在建模时参考这些现有设计",
                    projectId, existingConcepts.size()));
        } else {
            result.put("existing_model_summary", String.format(
                    "在项目 '%s' 中未找到高度相关的现有领域组件，这可能是一个新的业务领域",
                    projectId));
        }
    }

    private List<String> extractActors(String text) {
        List<String> actors = new ArrayList<>();
        String[] actorKeywords = {"用户", "管理员", "系统", "客户", "操作员", "审批人", "负责人", "角色",
                                 "买家", "卖家", "商家", "会员", "访客"};
        
        for (String keyword : actorKeywords) {
            if (text.contains(keyword)) {
                actors.add(keyword);
            }
        }
        
        if (actors.isEmpty()) {
            actors.add("系统用户");
        }
        
        return actors;
    }

    private List<Map<String, String>> extractScenarios(String text) {
        List<Map<String, String>> scenarios = new ArrayList<>();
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
        
        // 扩展的名词列表
        String[] commonNouns = {"订单", "商品", "用户", "账户", "支付", "地址", "库存", 
                               "价格", "数量", "状态", "时间", "记录", "流程", "规则",
                               "退款", "优惠", "券", "活动", "评价", "物流", "配送",
                               "会员", "积分", "等级", "权限", "角色", "通知", "消息"};
        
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
                               "支付", "退款", "发货", "签收", "评价", "计算", "验证",
                               "生成", "导出", "导入", "同步", "通知", "提醒", "确认"};
        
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
        String[] sentences = text.split("[。；;\\n]+");
        String[] ruleKeywords = {"必须", "不能", "只能", "至少", "最多", "如果", "当", "规则", "要求", "限制"};
        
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
        String[] verbs = {"创建", "修改", "删除", "查询", "提交", "审批", "执行", "处理", "管理",
                         "发起", "完成", "取消", "确认"};
        for (String verb : verbs) {
            if (sentence.contains(verb)) {
                return true;
            }
        }
        return false;
    }

    private String inferScenarioType(String sentence) {
        if (sentence.contains("查询") || sentence.contains("查看") || sentence.contains("获取")) {
            return "QUERY";
        } else if (sentence.contains("创建") || sentence.contains("新增") || sentence.contains("添加")) {
            return "COMMAND_CREATE";
        } else if (sentence.contains("修改") || sentence.contains("更新") || sentence.contains("编辑")) {
            return "COMMAND_UPDATE";
        } else if (sentence.contains("删除") || sentence.contains("取消") || sentence.contains("移除")) {
            return "COMMAND_DELETE";
        }
        return "COMMAND";
    }

    private String inferNounType(String noun) {
        String[] valueObjectCandidates = {"地址", "价格", "时间", "数量", "状态", "金额", "比例", "期限"};
        for (String vo : valueObjectCandidates) {
            if (noun.equals(vo)) {
                return "VALUE_OBJECT_CANDIDATE";
            }
        }
        return "ENTITY_CANDIDATE";
    }

    private String inferVerbType(String verb) {
        String[] commands = {"创建", "修改", "删除", "提交", "审批", "支付", "取消", "确认", "发起"};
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

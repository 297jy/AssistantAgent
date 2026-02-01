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
import com.alibaba.assistant.agent.extension.ddd.scanner.model.DomainComponentType;
import com.alibaba.assistant.agent.extension.ddd.store.DomainKnowledgeStore;
import com.alibaba.assistant.agent.extension.ddd.store.model.DomainComponentMatch;
import org.springframework.ai.chat.model.ToolContext;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 领域知识搜索工具。
 *
 * <p>从向量数据库中搜索现有的领域组件，用于：
 * <ul>
 * <li>在领域建模时查找可复用的现有组件</li>
 * <li>在代码生成时确定是新建还是修改现有代码</li>
 * <li>理解现有系统的领域模型</li>
 * </ul>
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
public class DomainKnowledgeSearchTool extends AbstractDDDCodeactTool {

    private static final String TOOL_NAME = "domain_knowledge_search";
    
    private static final String DESCRIPTION = """
            领域知识搜索器 - 从已扫描的项目中搜索相关的领域组件。
            
            功能：
            1. 语义搜索：根据业务描述或需求查找相关的领域组件
            2. 类型过滤：可按组件类型（聚合根、实体、值对象等）过滤
            3. 复用建议：提供组件的复用、扩展或新建建议
            
            输入：
            - query: 搜索查询（业务描述、需求描述或概念名称）
            - project_id: 项目标识符（必填）
            - component_types: 要搜索的组件类型列表（可选）
            - top_k: 返回结果数量（可选，默认5）
            
            输出：匹配的组件列表，包含相似度分数和复用建议
            
            使用场景：
            - 阶段一：查找是否存在相似的领域概念
            - 阶段三：确定是修改现有代码还是新建
            """;

    private static final String INPUT_SCHEMA = """
            {
                "type": "object",
                "properties": {
                    "query": {
                        "type": "string",
                        "description": "搜索查询文本，可以是业务描述、需求描述或概念名称"
                    },
                    "project_id": {
                        "type": "string",
                        "description": "项目唯一标识符"
                    },
                    "component_types": {
                        "type": "array",
                        "items": {
                            "type": "string",
                            "enum": ["AGGREGATE_ROOT", "ENTITY", "VALUE_OBJECT", "DOMAIN_SERVICE", "DOMAIN_EVENT", "REPOSITORY", "APPLICATION_SERVICE"]
                        },
                        "description": "要搜索的组件类型列表，不指定则搜索所有类型"
                    },
                    "top_k": {
                        "type": "integer",
                        "description": "返回结果数量，默认5"
                    }
                },
                "required": ["query", "project_id"]
            }
            """;

    private final DomainKnowledgeStore store;

    public DomainKnowledgeSearchTool(DomainKnowledgeStore store) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA);
        this.store = store;
    }

    @Override
    public DDDPhase getPhase() {
        // 可以在任何阶段使用
        return DDDPhase.PHASE_ONE_DOMAIN_MODELING;
    }

    @Override
    protected String doExecute(Map<String, Object> params, ToolContext toolContext) {
        String query = (String) params.get("query");
        String projectId = (String) params.get("project_id");
        
        if (query == null || query.isBlank()) {
            return buildErrorResponse("query不能为空");
        }
        if (projectId == null || projectId.isBlank()) {
            return buildErrorResponse("project_id不能为空");
        }

        int topK = params.containsKey("top_k") ? ((Number) params.get("top_k")).intValue() : 5;

        logger.info("DomainKnowledgeSearchTool#doExecute 搜索领域知识: query={}, project={}", query, projectId);

        try {
            List<DomainComponentMatch> matches;
            
            // 检查是否有类型过滤
            @SuppressWarnings("unchecked")
            List<String> typeStrings = (List<String>) params.get("component_types");
            
            if (typeStrings != null && !typeStrings.isEmpty()) {
                List<DomainComponentType> types = typeStrings.stream()
                        .map(DomainComponentType::valueOf)
                        .collect(Collectors.toList());
                matches = store.searchByTypeFilter(query, projectId, types, topK);
            } else {
                matches = store.searchByDescription(query, projectId, topK);
            }
            
            // 构建响应
            Map<String, Object> result = buildResponse(query, matches);
            
            logger.info("DomainKnowledgeSearchTool#doExecute 搜索完成: 匹配数={}", matches.size());
            
            return buildSuccessResponse(result);
            
        } catch (Exception e) {
            logger.error("DomainKnowledgeSearchTool#doExecute 搜索失败", e);
            return buildErrorResponse("搜索失败: " + e.getMessage());
        }
    }

    private Map<String, Object> buildResponse(String query, List<DomainComponentMatch> matches) {
        Map<String, Object> result = new LinkedHashMap<>();
        
        result.put("query", query);
        result.put("total_matches", matches.size());
        
        if (matches.isEmpty()) {
            result.put("matches", Collections.emptyList());
            result.put("summary", "未找到相关的领域组件，建议新建相关概念");
            result.put("recommendation", "CREATE_NEW");
            return result;
        }
        
        // 格式化匹配结果
        List<Map<String, Object>> matchList = new ArrayList<>();
        
        for (DomainComponentMatch match : matches) {
            Map<String, Object> matchInfo = new LinkedHashMap<>();
            DomainComponentSemantics semantics = match.getSemantics();
            
            matchInfo.put("class_name", semantics.getClassName());
            matchInfo.put("fully_qualified_name", semantics.getFullyQualifiedName());
            matchInfo.put("type", semantics.getType() != null ? semantics.getType().getChineseName() : "未知");
            matchInfo.put("domain_context", semantics.getDomainContext());
            matchInfo.put("business_description", semantics.getBusinessDescription());
            matchInfo.put("similarity_score", String.format("%.2f", match.getSimilarityScore()));
            matchInfo.put("suggested_action", match.getSuggestedAction().getLabel());
            matchInfo.put("action_description", match.getSuggestedAction().getDescription());
            
            // 添加职责信息
            if (semantics.getResponsibilities() != null && !semantics.getResponsibilities().isEmpty()) {
                matchInfo.put("responsibilities", semantics.getResponsibilities());
            }
            
            // 添加文件路径
            if (semantics.getFilePath() != null) {
                matchInfo.put("file_path", semantics.getFilePath());
            }
            
            matchList.add(matchInfo);
        }
        
        result.put("matches", matchList);
        
        // 生成综合建议
        DomainComponentMatch bestMatch = matches.get(0);
        String summary;
        String recommendation;
        
        if (bestMatch.getSimilarityScore() >= 0.85) {
            summary = String.format("找到高度相关的组件 '%s'（相似度%.0f%%），建议直接复用或扩展",
                    bestMatch.getSemantics().getClassName(),
                    bestMatch.getSimilarityScore() * 100);
            recommendation = "REUSE_OR_EXTEND";
        } else if (bestMatch.getSimilarityScore() >= 0.6) {
            summary = String.format("找到相关的组件 '%s'（相似度%.0f%%），可参考其设计或进行修改",
                    bestMatch.getSemantics().getClassName(),
                    bestMatch.getSimilarityScore() * 100);
            recommendation = "REFERENCE_OR_MODIFY";
        } else {
            summary = String.format("找到弱相关的组件（最高相似度%.0f%%），建议新建但可参考现有设计",
                    bestMatch.getSimilarityScore() * 100);
            recommendation = "CREATE_NEW_WITH_REFERENCE";
        }
        
        result.put("summary", summary);
        result.put("recommendation", recommendation);
        
        // 按类型统计
        Map<String, Long> countByType = matches.stream()
                .filter(m -> m.getSemantics().getType() != null)
                .collect(Collectors.groupingBy(
                        m -> m.getSemantics().getType().getChineseName(),
                        Collectors.counting()
                ));
        result.put("count_by_type", countByType);
        
        return result;
    }

    @Override
    protected String getInputSchemaJson() {
        return INPUT_SCHEMA;
    }
}

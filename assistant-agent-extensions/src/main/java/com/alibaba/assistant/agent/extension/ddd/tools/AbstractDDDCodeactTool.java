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

import com.alibaba.assistant.agent.common.enums.Language;
import com.alibaba.assistant.agent.common.tools.CodeactToolMetadata;
import com.alibaba.assistant.agent.common.tools.DefaultCodeactToolMetadata;
import com.alibaba.assistant.agent.common.tools.definition.CodeactToolDefinition;
import com.alibaba.assistant.agent.common.tools.definition.DefaultCodeactToolDefinition;
import com.alibaba.assistant.agent.common.tools.definition.ParameterNode;
import com.alibaba.assistant.agent.common.tools.definition.ParameterTree;
import com.alibaba.assistant.agent.common.tools.definition.ParameterType;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.definition.ToolDefinition;

import java.util.*;

/**
 * DDD CodeactTool 抽象基类。
 *
 * <p>提供DDD工具的通用功能：
 * <ul>
 * <li>JSON参数解析</li>
 * <li>ToolDefinition和CodeactToolDefinition构建</li>
 * <li>CodeactToolMetadata构建</li>
 * </ul>
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
public abstract class AbstractDDDCodeactTool implements DDDCodeactTool {

    protected static final Logger logger = LoggerFactory.getLogger(AbstractDDDCodeactTool.class);

    protected final ObjectMapper objectMapper;
    protected final ToolDefinition toolDefinition;
    protected final CodeactToolDefinition codeactDefinition;
    protected final CodeactToolMetadata codeactMetadata;

    protected AbstractDDDCodeactTool(String toolName, String description, String inputSchema) {
        this.objectMapper = new ObjectMapper();
        this.toolDefinition = buildToolDefinition(toolName, description, inputSchema);
        this.codeactDefinition = buildCodeactDefinition(toolName, description, inputSchema);
        this.codeactMetadata = buildCodeactMetadata(toolName);
    }

    @Override
    public String call(String toolInput) {
        return call(toolInput, null);
    }

    @Override
    public String call(String toolInput, ToolContext toolContext) {
        logger.info("{}#call 执行工具调用, input={}", getClass().getSimpleName(), toolInput);
        try {
            Map<String, Object> params = parseInput(toolInput);
            return doExecute(params, toolContext);
        } catch (Exception e) {
            logger.error("{}#call 工具执行失败", getClass().getSimpleName(), e);
            return buildErrorResponse(e.getMessage());
        }
    }

    /**
     * 执行具体的工具逻辑。
     *
     * @param params 解析后的参数
     * @param toolContext 工具上下文
     * @return 执行结果JSON字符串
     */
    protected abstract String doExecute(Map<String, Object> params, ToolContext toolContext);

    /**
     * 获取工具的输入Schema JSON。
     *
     * @return 输入Schema JSON字符串
     */
    protected abstract String getInputSchemaJson();

    @Override
    public ToolDefinition getToolDefinition() {
        return toolDefinition;
    }

    @Override
    public CodeactToolDefinition getCodeactDefinition() {
        return codeactDefinition;
    }

    @Override
    public CodeactToolMetadata getCodeactMetadata() {
        return codeactMetadata;
    }

    /**
     * 解析JSON输入为Map。
     */
    protected Map<String, Object> parseInput(String toolInput) {
        if (toolInput == null || toolInput.isBlank()) {
            return new HashMap<>();
        }
        try {
            return objectMapper.readValue(toolInput, Map.class);
        } catch (JsonProcessingException e) {
            logger.warn("{}#parseInput JSON解析失败，使用空Map", getClass().getSimpleName());
            return new HashMap<>();
        }
    }

    /**
     * 构建成功响应。
     */
    protected String buildSuccessResponse(Object data) {
        try {
            Map<String, Object> response = new LinkedHashMap<>();
            response.put("success", true);
            response.put("data", data);
            return objectMapper.writeValueAsString(response);
        } catch (JsonProcessingException e) {
            return "{\"success\": true, \"data\": \"执行成功\"}";
        }
    }

    /**
     * 构建错误响应。
     */
    protected String buildErrorResponse(String errorMessage) {
        try {
            Map<String, Object> response = new LinkedHashMap<>();
            response.put("success", false);
            response.put("error", errorMessage);
            return objectMapper.writeValueAsString(response);
        } catch (JsonProcessingException e) {
            return "{\"success\": false, \"error\": \"" + errorMessage + "\"}";
        }
    }

    private ToolDefinition buildToolDefinition(String toolName, String description, String inputSchema) {
        return ToolDefinition.builder()
                .name(toolName)
                .description(description)
                .inputSchema(inputSchema)
                .build();
    }

    private CodeactToolDefinition buildCodeactDefinition(String toolName, String description, String inputSchema) {
        ParameterTree parameterTree = parseParameterTree(inputSchema);
        return DefaultCodeactToolDefinition.builder()
                .name(toolName)
                .description(description)
                .inputSchema(inputSchema)
                .parameterTree(parameterTree)
                .returnDescription("DDD分析/生成结果")
                .returnTypeHint("Dict[str, Any]")
                .build();
    }

    private CodeactToolMetadata buildCodeactMetadata(String toolName) {
        return DefaultCodeactToolMetadata.builder()
                .supportedLanguages(Arrays.asList(Language.PYTHON, Language.JAVA))
                .targetClassName("ddd_tools")
                .targetClassDescription("DDD领域驱动设计工具集")
                .returnDirect(false)
                .build();
    }

    private ParameterTree parseParameterTree(String inputSchema) {
        if (inputSchema == null || inputSchema.isBlank()) {
            return ParameterTree.empty();
        }
        try {
            JsonNode root = objectMapper.readTree(inputSchema);
            JsonNode properties = root.get("properties");
            JsonNode required = root.get("required");

            ParameterTree.Builder builder = ParameterTree.builder();
            builder.rawInputSchema(inputSchema);
            
            if (properties != null) {
                Iterator<Map.Entry<String, JsonNode>> fields = properties.fields();
                Set<String> requiredSet = new HashSet<>();
                if (required != null && required.isArray()) {
                    for (JsonNode r : required) {
                        requiredSet.add(r.asText());
                    }
                }

                while (fields.hasNext()) {
                    Map.Entry<String, JsonNode> field = fields.next();
                    String paramName = field.getKey();
                    JsonNode paramNode = field.getValue();

                    String typeStr = paramNode.has("type") ? paramNode.get("type").asText() : "string";
                    String desc = paramNode.has("description") ? paramNode.get("description").asText() : "";
                    boolean isRequired = requiredSet.contains(paramName);

                    ParameterType paramType = parseParameterType(typeStr);
                    ParameterNode paramNode2 = ParameterNode.builder()
                            .name(paramName)
                            .type(paramType)
                            .description(desc)
                            .required(isRequired)
                            .build();
                    builder.addParameter(paramNode2);
                }
            }
            return builder.build();
        } catch (JsonProcessingException e) {
            logger.warn("解析inputSchema失败", e);
            return ParameterTree.empty();
        }
    }

    private ParameterType parseParameterType(String typeStr) {
        if (typeStr == null) return ParameterType.UNKNOWN;
        switch (typeStr.toLowerCase()) {
            case "string": return ParameterType.STRING;
            case "integer": return ParameterType.INTEGER;
            case "number": return ParameterType.NUMBER;
            case "boolean": return ParameterType.BOOLEAN;
            case "array": return ParameterType.ARRAY;
            case "object": return ParameterType.OBJECT;
            default: return ParameterType.UNKNOWN;
        }
    }
}

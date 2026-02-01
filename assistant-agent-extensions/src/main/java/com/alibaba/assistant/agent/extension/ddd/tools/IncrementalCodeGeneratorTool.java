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
 * 增量代码生成器 - 支持在现有代码基础上进行修改。
 *
 * <p>相比原始的DDDCodeGeneratorTool，本工具：
 * <ul>
 * <li>区分新建文件和修改现有文件</li>
 * <li>生成代码修改片段而非完整文件（对于已存在的文件）</li>
 * <li>提供详细的集成点说明</li>
 * </ul>
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
public class IncrementalCodeGeneratorTool extends AbstractDDDCodeactTool {

    private static final String TOOL_NAME = "incremental_code_generator";
    
    private static final String DESCRIPTION = """
            增量代码生成器 - 在现有代码基础上生成增量DDD代码。
            
            功能：
            1. 区分新建文件和修改现有文件
            2. 对已存在的文件生成修改片段
            3. 提供详细的集成说明
            
            输入：
            - domain_model: 确认的领域模型
            - business_flows: 确认的业务流程
            - project_id: 项目ID（用于查询现有组件）
            - codebase_scan_result: 代码库扫描结果
            
            输出：JSON格式的生成结果，包含：
            - new_files: 需要新建的文件
            - modified_files: 需要修改的文件
            - integration_points: 集成点说明
            - risk_warnings: 风险提示
            
            使用场景：在现有项目基础上增量添加DDD代码。
            """;

    private static final String INPUT_SCHEMA = """
            {
                "type": "object",
                "properties": {
                    "domain_model": {
                        "type": "object",
                        "description": "确认的领域模型"
                    },
                    "business_flows": {
                        "type": "object",
                        "description": "确认的业务流程"
                    },
                    "project_id": {
                        "type": "string",
                        "description": "项目ID，用于查询现有组件"
                    },
                    "codebase_scan_result": {
                        "type": "object",
                        "description": "代码库扫描结果"
                    }
                },
                "required": ["domain_model", "business_flows", "project_id"]
            }
            """;

    private final DomainKnowledgeStore knowledgeStore;

    public IncrementalCodeGeneratorTool(DomainKnowledgeStore knowledgeStore) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA);
        this.knowledgeStore = knowledgeStore;
    }

    @Override
    public DDDPhase getPhase() {
        return DDDPhase.PHASE_THREE_CODE_GENERATION;
    }

    @Override
    protected String doExecute(Map<String, Object> params, ToolContext toolContext) {
        @SuppressWarnings("unchecked")
        Map<String, Object> domainModel = (Map<String, Object>) params.get("domain_model");
        @SuppressWarnings("unchecked")
        Map<String, Object> businessFlows = (Map<String, Object>) params.get("business_flows");
        String projectId = (String) params.get("project_id");
        @SuppressWarnings("unchecked")
        Map<String, Object> codebaseScanResult = (Map<String, Object>) params.get("codebase_scan_result");
        
        if (domainModel == null) {
            return buildErrorResponse("domain_model不能为空");
        }
        if (businessFlows == null) {
            return buildErrorResponse("business_flows不能为空");
        }
        if (projectId == null || projectId.isBlank()) {
            return buildErrorResponse("project_id不能为空");
        }

        logger.info("IncrementalCodeGeneratorTool#doExecute 生成增量DDD代码, projectId={}", projectId);

        try {
            Map<String, Object> result = generateIncrementalCode(domainModel, businessFlows, projectId, codebaseScanResult);
            return buildSuccessResponse(result);
        } catch (Exception e) {
            logger.error("IncrementalCodeGeneratorTool#doExecute 生成失败", e);
            return buildErrorResponse("生成失败: " + e.getMessage());
        }
    }

    private Map<String, Object> generateIncrementalCode(
            Map<String, Object> domainModel,
            Map<String, Object> businessFlows,
            String projectId,
            Map<String, Object> codebaseScanResult) {
        
        Map<String, Object> result = new LinkedHashMap<>();
        
        // 提取代码风格信息
        CodeStyle codeStyle = extractCodeStyle(codebaseScanResult);
        
        // 获取现有组件
        List<DomainComponentSemantics> existingComponents = knowledgeStore.findAllByProject(projectId);
        Map<String, DomainComponentSemantics> existingByName = existingComponents.stream()
                .collect(Collectors.toMap(
                        DomainComponentSemantics::getClassName,
                        c -> c,
                        (a, b) -> a
                ));
        
        List<Map<String, Object>> newFiles = new ArrayList<>();
        List<Map<String, Object>> modifiedFiles = new ArrayList<>();
        List<String> integrationPoints = new ArrayList<>();
        List<String> riskWarnings = new ArrayList<>();
        
        // 从领域模型中提取要生成的组件
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> contexts = (List<Map<String, Object>>) 
            domainModel.getOrDefault("bounded_contexts", Collections.emptyList());
        
        for (Map<String, Object> context : contexts) {
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> aggregates = (List<Map<String, Object>>) 
                context.getOrDefault("aggregates", Collections.emptyList());
            
            for (Map<String, Object> aggregate : aggregates) {
                // 处理聚合根
                @SuppressWarnings("unchecked")
                Map<String, Object> root = (Map<String, Object>) aggregate.get("aggregate_root");
                if (root != null) {
                    processComponent(root, DomainComponentType.AGGREGATE_ROOT, existingByName, 
                            codeStyle, businessFlows, newFiles, modifiedFiles, integrationPoints);
                }
                
                // 处理实体
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> entities = (List<Map<String, Object>>) 
                    aggregate.getOrDefault("entities", Collections.emptyList());
                for (Map<String, Object> entity : entities) {
                    processComponent(entity, DomainComponentType.ENTITY, existingByName,
                            codeStyle, businessFlows, newFiles, modifiedFiles, integrationPoints);
                }
                
                // 处理值对象
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> valueObjects = (List<Map<String, Object>>) 
                    aggregate.getOrDefault("value_objects", Collections.emptyList());
                for (Map<String, Object> vo : valueObjects) {
                    processComponent(vo, DomainComponentType.VALUE_OBJECT, existingByName,
                            codeStyle, businessFlows, newFiles, modifiedFiles, integrationPoints);
                }
            }
        }
        
        // 处理领域事件
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> events = (List<Map<String, Object>>) 
            domainModel.getOrDefault("domain_events", Collections.emptyList());
        for (Map<String, Object> event : events) {
            processComponent(event, DomainComponentType.DOMAIN_EVENT, existingByName,
                    codeStyle, businessFlows, newFiles, modifiedFiles, integrationPoints);
        }
        
        // 处理领域服务
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> services = (List<Map<String, Object>>) 
            domainModel.getOrDefault("domain_services", Collections.emptyList());
        for (Map<String, Object> service : services) {
            processComponent(service, DomainComponentType.DOMAIN_SERVICE, existingByName,
                    codeStyle, businessFlows, newFiles, modifiedFiles, integrationPoints);
        }
        
        // 生成风险提示
        if (!modifiedFiles.isEmpty()) {
            riskWarnings.add("⚠️ 有 " + modifiedFiles.size() + " 个文件需要修改，请仔细审查修改内容");
        }
        riskWarnings.add("⚠️ 生成的代码需要人工评审，确保业务逻辑正确性");
        riskWarnings.add("⚠️ 建议先在开发分支测试后再合并到主分支");
        
        result.put("new_files", newFiles);
        result.put("modified_files", modifiedFiles);
        result.put("integration_points", integrationPoints);
        result.put("risk_warnings", riskWarnings);
        
        // 统计信息
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("new_files_count", newFiles.size());
        summary.put("modified_files_count", modifiedFiles.size());
        summary.put("total_changes", newFiles.size() + modifiedFiles.size());
        result.put("summary", summary);
        
        // 格式化输出
        result.put("formatted_output", generateFormattedOutput(newFiles, modifiedFiles, integrationPoints, riskWarnings));
        
        return result;
    }

    private void processComponent(Map<String, Object> component, 
                                   DomainComponentType type,
                                   Map<String, DomainComponentSemantics> existingByName,
                                   CodeStyle codeStyle,
                                   Map<String, Object> businessFlows,
                                   List<Map<String, Object>> newFiles,
                                   List<Map<String, Object>> modifiedFiles,
                                   List<String> integrationPoints) {
        
        String name = (String) component.get("name");
        if (name == null) return;
        
        // 检查是否存在同名组件
        DomainComponentSemantics existing = existingByName.get(name);
        
        if (existing != null) {
            // 生成修改建议
            Map<String, Object> modification = generateModification(component, existing, type, codeStyle, businessFlows);
            modifiedFiles.add(modification);
            
            integrationPoints.add(String.format(
                    "修改现有%s '%s': %s",
                    type.getChineseName(), name, modification.get("change_summary")));
        } else {
            // 生成新文件
            Map<String, Object> newFile = generateNewFile(component, type, codeStyle, businessFlows);
            newFiles.add(newFile);
            
            if (type == DomainComponentType.AGGREGATE_ROOT) {
                // 同时生成仓库接口
                Map<String, Object> repoFile = generateRepositoryFile(name, codeStyle);
                newFiles.add(repoFile);
                
                integrationPoints.add(String.format(
                        "新增%s '%s'，需在ApplicationService中注入对应的Repository",
                        type.getChineseName(), name));
            } else if (type == DomainComponentType.DOMAIN_EVENT) {
                integrationPoints.add(String.format(
                        "新增%s '%s'，需配置事件监听器处理该事件",
                        type.getChineseName(), name));
            }
        }
    }

    private Map<String, Object> generateModification(Map<String, Object> newComponent,
                                                      DomainComponentSemantics existing,
                                                      DomainComponentType type,
                                                      CodeStyle codeStyle,
                                                      Map<String, Object> businessFlows) {
        Map<String, Object> modification = new LinkedHashMap<>();
        String name = (String) newComponent.get("name");
        
        modification.put("file_name", name + ".java");
        modification.put("file_path", existing.getFilePath());
        modification.put("type", type.name());
        modification.put("change_type", "MODIFY");
        
        // 分析需要添加的内容
        List<Map<String, Object>> changes = new ArrayList<>();
        
        // 检查是否需要添加新属性
        @SuppressWarnings("unchecked")
        List<String> newProperties = (List<String>) newComponent.getOrDefault("new_properties", Collections.emptyList());
        for (String prop : newProperties) {
            Map<String, Object> change = new LinkedHashMap<>();
            change.put("change_type", "ADD_FIELD");
            change.put("description", "添加新属性: " + prop);
            change.put("code_snippet", String.format("    private String %s;", prop));
            change.put("insert_after", "// 属性区域");
            changes.add(change);
        }
        
        // 检查是否需要添加新方法
        @SuppressWarnings("unchecked")
        List<Map<String, String>> newMethods = (List<Map<String, String>>) 
            newComponent.getOrDefault("new_methods", Collections.emptyList());
        for (Map<String, String> method : newMethods) {
            Map<String, Object> change = new LinkedHashMap<>();
            change.put("change_type", "ADD_METHOD");
            change.put("description", "添加新方法: " + method.get("name"));
            change.put("code_snippet", generateMethodSnippet(method, codeStyle));
            change.put("insert_after", "// 方法区域");
            changes.add(change);
        }
        
        // 如果没有具体的修改，生成通用的扩展建议
        if (changes.isEmpty()) {
            Map<String, Object> generalChange = new LinkedHashMap<>();
            generalChange.put("change_type", "EXTEND");
            generalChange.put("description", "根据新需求扩展现有功能");
            generalChange.put("suggestion", String.format(
                    "现有组件 '%s' 已包含基本功能，建议在以下位置添加新需求相关的业务方法:\n" +
                    "1. 如果是状态变更，添加对应的领域方法\n" +
                    "2. 如果是新增属性，添加对应的字段和getter\n" +
                    "3. 如果是新增业务规则，在验证方法中添加",
                    name));
            changes.add(generalChange);
        }
        
        modification.put("changes", changes);
        modification.put("change_summary", String.format("共 %d 处修改", changes.size()));
        
        // 添加原有信息供参考
        Map<String, Object> existingInfo = new LinkedHashMap<>();
        existingInfo.put("business_description", existing.getBusinessDescription());
        existingInfo.put("responsibilities", existing.getResponsibilities());
        existingInfo.put("domain_context", existing.getDomainContext());
        modification.put("existing_component_info", existingInfo);
        
        return modification;
    }

    private Map<String, Object> generateNewFile(Map<String, Object> component,
                                                 DomainComponentType type,
                                                 CodeStyle codeStyle,
                                                 Map<String, Object> businessFlows) {
        Map<String, Object> file = new LinkedHashMap<>();
        String name = (String) component.get("name");
        
        file.put("file_name", name + ".java");
        file.put("type", type.name());
        file.put("change_type", "CREATE");
        
        // 确定包路径
        String packagePath = switch (type) {
            case AGGREGATE_ROOT -> codeStyle.domainPackage + ".aggregate";
            case ENTITY -> codeStyle.domainPackage + ".entity";
            case VALUE_OBJECT -> codeStyle.domainPackage + ".valueobject";
            case DOMAIN_SERVICE -> codeStyle.domainPackage + ".service";
            case DOMAIN_EVENT -> codeStyle.domainPackage + ".event";
            case REPOSITORY -> codeStyle.domainPackage + ".repository";
            default -> codeStyle.domainPackage;
        };
        file.put("package_path", packagePath);
        
        // 生成代码内容
        String content = generateCodeContent(name, type, component, codeStyle, businessFlows);
        file.put("content", content);
        file.put("reason", "新增" + type.getChineseName() + "以满足新需求");
        
        return file;
    }

    private Map<String, Object> generateRepositoryFile(String aggregateName, CodeStyle codeStyle) {
        Map<String, Object> file = new LinkedHashMap<>();
        
        file.put("file_name", aggregateName + "Repository.java");
        file.put("type", "REPOSITORY");
        file.put("change_type", "CREATE");
        file.put("package_path", codeStyle.domainPackage + ".repository");
        file.put("reason", "为聚合根" + aggregateName + "创建仓库接口");
        
        StringBuilder code = new StringBuilder();
        code.append("package ").append(codeStyle.domainPackage).append(".repository;\n\n");
        code.append("import ").append(codeStyle.domainPackage).append(".aggregate.").append(aggregateName).append(";\n");
        code.append("import java.util.Optional;\n\n");
        code.append("/**\n");
        code.append(" * ").append(aggregateName).append("仓库接口\n");
        code.append(" */\n");
        code.append("public interface ").append(aggregateName).append("Repository {\n\n");
        code.append("    Optional<").append(aggregateName).append("> findById(Long id);\n\n");
        code.append("    ").append(aggregateName).append(" save(").append(aggregateName).append(" aggregate);\n\n");
        code.append("    void delete(").append(aggregateName).append(" aggregate);\n\n");
        code.append("}\n");
        
        file.put("content", code.toString());
        
        return file;
    }

    private String generateCodeContent(String name, DomainComponentType type,
                                        Map<String, Object> component,
                                        CodeStyle codeStyle,
                                        Map<String, Object> businessFlows) {
        return switch (type) {
            case AGGREGATE_ROOT -> generateAggregateRootCode(name, component, codeStyle);
            case ENTITY -> generateEntityCode(name, component, codeStyle);
            case VALUE_OBJECT -> generateValueObjectCode(name, component, codeStyle);
            case DOMAIN_SERVICE -> generateDomainServiceCode(name, component, codeStyle);
            case DOMAIN_EVENT -> generateDomainEventCode(name, component, codeStyle);
            default -> "// TODO: 实现 " + name;
        };
    }

    private String generateAggregateRootCode(String name, Map<String, Object> component, CodeStyle codeStyle) {
        StringBuilder code = new StringBuilder();
        code.append("package ").append(codeStyle.domainPackage).append(".aggregate;\n\n");
        
        code.append("import java.time.LocalDateTime;\n");
        if (codeStyle.useJpa) {
            code.append("import jakarta.persistence.*;\n");
        }
        if (codeStyle.useLombok) {
            code.append("import lombok.*;\n");
        }
        code.append("\n");
        
        if (codeStyle.useJpa) {
            code.append("@Entity\n");
            code.append("@Table(name = \"").append(toSnakeCase(name)).append("\")\n");
        }
        if (codeStyle.useLombok) {
            code.append("@Getter\n");
            code.append("@NoArgsConstructor(access = AccessLevel.PROTECTED)\n");
        }
        
        code.append("public class ").append(name).append(" {\n\n");
        
        if (codeStyle.useJpa) {
            code.append("    @Id\n");
            code.append("    @GeneratedValue(strategy = GenerationType.IDENTITY)\n");
        }
        code.append("    private Long id;\n\n");
        code.append("    private String status;\n");
        code.append("    private LocalDateTime createdAt;\n");
        code.append("    private LocalDateTime updatedAt;\n\n");
        
        code.append("    public static ").append(name).append(" create() {\n");
        code.append("        ").append(name).append(" instance = new ").append(name).append("();\n");
        code.append("        instance.status = \"CREATED\";\n");
        code.append("        instance.createdAt = LocalDateTime.now();\n");
        code.append("        instance.updatedAt = LocalDateTime.now();\n");
        code.append("        return instance;\n");
        code.append("    }\n\n");
        
        code.append("}\n");
        return code.toString();
    }

    private String generateEntityCode(String name, Map<String, Object> component, CodeStyle codeStyle) {
        StringBuilder code = new StringBuilder();
        code.append("package ").append(codeStyle.domainPackage).append(".entity;\n\n");
        
        if (codeStyle.useJpa) {
            code.append("import jakarta.persistence.*;\n");
        }
        if (codeStyle.useLombok) {
            code.append("import lombok.*;\n");
        }
        code.append("\n");
        
        if (codeStyle.useJpa) {
            code.append("@Entity\n");
        }
        if (codeStyle.useLombok) {
            code.append("@Getter\n@Setter\n@NoArgsConstructor\n");
        }
        
        code.append("public class ").append(name).append(" {\n\n");
        
        if (codeStyle.useJpa) {
            code.append("    @Id\n");
            code.append("    @GeneratedValue(strategy = GenerationType.IDENTITY)\n");
        }
        code.append("    private Long id;\n\n");
        code.append("}\n");
        return code.toString();
    }

    private String generateValueObjectCode(String name, Map<String, Object> component, CodeStyle codeStyle) {
        StringBuilder code = new StringBuilder();
        code.append("package ").append(codeStyle.domainPackage).append(".valueobject;\n\n");
        
        if (codeStyle.useJpa) {
            code.append("import jakarta.persistence.Embeddable;\n");
        }
        if (codeStyle.useLombok) {
            code.append("import lombok.*;\n");
        }
        code.append("import java.util.Objects;\n\n");
        
        if (codeStyle.useJpa) {
            code.append("@Embeddable\n");
        }
        if (codeStyle.useLombok) {
            code.append("@Getter\n@AllArgsConstructor\n@NoArgsConstructor(access = AccessLevel.PROTECTED)\n");
        }
        
        code.append("public final class ").append(name).append(" {\n\n");
        code.append("    // TODO: 添加值对象属性\n\n");
        code.append("    @Override\n");
        code.append("    public boolean equals(Object o) {\n");
        code.append("        if (this == o) return true;\n");
        code.append("        if (o == null || getClass() != o.getClass()) return false;\n");
        code.append("        return true; // TODO: 实现equals\n");
        code.append("    }\n\n");
        code.append("    @Override\n");
        code.append("    public int hashCode() {\n");
        code.append("        return Objects.hash(); // TODO: 实现hashCode\n");
        code.append("    }\n\n");
        code.append("}\n");
        return code.toString();
    }

    private String generateDomainServiceCode(String name, Map<String, Object> component, CodeStyle codeStyle) {
        StringBuilder code = new StringBuilder();
        code.append("package ").append(codeStyle.domainPackage).append(".service;\n\n");
        code.append("import org.springframework.stereotype.Service;\n\n");
        
        code.append("@Service\n");
        code.append("public class ").append(name).append(" {\n\n");
        code.append("    // TODO: 实现跨聚合的业务逻辑\n\n");
        code.append("}\n");
        return code.toString();
    }

    private String generateDomainEventCode(String name, Map<String, Object> component, CodeStyle codeStyle) {
        StringBuilder code = new StringBuilder();
        code.append("package ").append(codeStyle.domainPackage).append(".event;\n\n");
        code.append("import java.time.LocalDateTime;\n");
        if (codeStyle.useLombok) {
            code.append("import lombok.*;\n");
        }
        code.append("\n");
        
        if (codeStyle.useLombok) {
            code.append("@Getter\n@AllArgsConstructor\n");
        }
        
        code.append("public class ").append(name).append(" {\n\n");
        code.append("    private final Long aggregateId;\n");
        code.append("    private final LocalDateTime occurredAt;\n\n");
        
        if (!codeStyle.useLombok) {
            code.append("    public ").append(name).append("(Long aggregateId) {\n");
            code.append("        this.aggregateId = aggregateId;\n");
            code.append("        this.occurredAt = LocalDateTime.now();\n");
            code.append("    }\n\n");
        }
        
        code.append("}\n");
        return code.toString();
    }

    private String generateMethodSnippet(Map<String, String> method, CodeStyle codeStyle) {
        String methodName = method.getOrDefault("name", "doSomething");
        String description = method.getOrDefault("description", "");
        
        return String.format("""
                    /**
                     * %s
                     */
                    public void %s() {
                        // TODO: 实现业务逻辑
                    }
                """, description, methodName);
    }

    private CodeStyle extractCodeStyle(Map<String, Object> scanResult) {
        CodeStyle style = new CodeStyle();
        
        if (scanResult == null) {
            return style;
        }
        
        @SuppressWarnings("unchecked")
        Map<String, Object> packageStructure = (Map<String, Object>) scanResult.get("package_structure");
        if (packageStructure != null) {
            style.basePackage = (String) packageStructure.getOrDefault("base_package", "com.example");
            @SuppressWarnings("unchecked")
            Map<String, String> layerMapping = (Map<String, String>) packageStructure.get("layer_mapping");
            if (layerMapping != null) {
                style.domainPackage = layerMapping.getOrDefault("domain", style.basePackage + ".domain");
            } else {
                style.domainPackage = style.basePackage + ".domain";
            }
        }
        
        @SuppressWarnings("unchecked")
        Map<String, Object> codeStyleInfo = (Map<String, Object>) scanResult.get("code_style");
        if (codeStyleInfo != null) {
            style.useLombok = Boolean.TRUE.equals(codeStyleInfo.get("uses_lombok"));
            style.useJpa = Boolean.TRUE.equals(codeStyleInfo.get("uses_jpa"));
        }
        
        return style;
    }

    private String generateFormattedOutput(List<Map<String, Object>> newFiles,
                                            List<Map<String, Object>> modifiedFiles,
                                            List<String> integrationPoints,
                                            List<String> riskWarnings) {
        StringBuilder sb = new StringBuilder();
        sb.append("【增量代码生成结果】\n\n");
        
        sb.append("## 新建文件（").append(newFiles.size()).append("个）\n");
        for (Map<String, Object> file : newFiles) {
            sb.append("- **").append(file.get("file_name")).append("** (")
              .append(file.get("type")).append(")\n");
            sb.append("  路径: ").append(file.get("package_path")).append("\n");
            sb.append("  原因: ").append(file.get("reason")).append("\n");
        }
        sb.append("\n");
        
        sb.append("## 修改文件（").append(modifiedFiles.size()).append("个）\n");
        for (Map<String, Object> file : modifiedFiles) {
            sb.append("- **").append(file.get("file_name")).append("**\n");
            sb.append("  ").append(file.get("change_summary")).append("\n");
        }
        sb.append("\n");
        
        sb.append("## 集成说明\n");
        for (String point : integrationPoints) {
            sb.append("- ").append(point).append("\n");
        }
        sb.append("\n");
        
        sb.append("## 风险提示\n");
        for (String warning : riskWarnings) {
            sb.append("- ").append(warning).append("\n");
        }
        sb.append("\n");
        
        return sb.toString();
    }

    private String toSnakeCase(String camelCase) {
        return camelCase.replaceAll("([a-z])([A-Z])", "$1_$2").toLowerCase();
    }

    private static class CodeStyle {
        String basePackage = "com.example";
        String domainPackage = "com.example.domain";
        boolean useLombok = true;
        boolean useJpa = true;
    }

    @Override
    protected String getInputSchemaJson() {
        return INPUT_SCHEMA;
    }
}

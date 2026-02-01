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
 * DDD代码生成器 - DDD阶段三工具。
 *
 * <p>基于确认的领域模型、业务流程和现有代码上下文，生成增量DDD代码：
 * <ul>
 * <li>聚合根、实体、值对象</li>
 * <li>领域事件</li>
 * <li>领域服务</li>
 * <li>仓库接口</li>
 * </ul>
 *
 * <p>生成代码遵循：
 * <ul>
 * <li>与现有代码风格保持一致</li>
 * <li>仅生成增量代码，不破坏现有结构</li>
 * <li>标注集成点和风险提示</li>
 * </ul>
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
public class DDDCodeGeneratorTool extends AbstractDDDCodeactTool {

    private static final String TOOL_NAME = "ddd_code_generator";
    
    private static final String DESCRIPTION = """
            DDD代码生成器 - 生成符合DDD规范的增量Java代码。
            
            输入：
            - domain_model: 确认的领域模型
            - business_flows: 确认的业务流程
            - codebase_scan_result: 代码库扫描结果（来自codebase_scanner）
            
            输出：JSON格式的生成结果，包含：
            - code_files: 生成的代码文件列表
            - integration_points: 与现有代码的集成点
            - risk_warnings: 风险提示
            
            注意：
            - 必须引用用户提供的现有代码
            - 禁止假设不存在的类/包
            - 仅生成增量代码
            
            使用场景：DDD阶段三的最终输出。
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
                    "codebase_scan_result": {
                        "type": "object",
                        "description": "代码库扫描结果"
                    }
                },
                "required": ["domain_model", "business_flows", "codebase_scan_result"]
            }
            """;

    public DDDCodeGeneratorTool() {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA);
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
        @SuppressWarnings("unchecked")
        Map<String, Object> codebaseScanResult = (Map<String, Object>) params.get("codebase_scan_result");
        
        if (domainModel == null) {
            return buildErrorResponse("domain_model不能为空");
        }
        if (businessFlows == null) {
            return buildErrorResponse("business_flows不能为空");
        }
        if (codebaseScanResult == null) {
            return buildErrorResponse("codebase_scan_result不能为空");
        }

        logger.info("DDDCodeGeneratorTool#doExecute 生成DDD代码");

        Map<String, Object> result = generateDDDCode(domainModel, businessFlows, codebaseScanResult);
        
        return buildSuccessResponse(result);
    }

    private Map<String, Object> generateDDDCode(
            Map<String, Object> domainModel,
            Map<String, Object> businessFlows,
            Map<String, Object> codebaseScanResult) {
        
        Map<String, Object> result = new LinkedHashMap<>();
        
        // 提取代码风格信息
        CodeStyle codeStyle = extractCodeStyle(codebaseScanResult);
        
        // 生成代码文件
        List<Map<String, Object>> codeFiles = new ArrayList<>();
        
        // 从领域模型中提取限界上下文
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> contexts = (List<Map<String, Object>>) 
            domainModel.getOrDefault("bounded_contexts", Collections.emptyList());
        
        for (Map<String, Object> context : contexts) {
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> aggregates = (List<Map<String, Object>>) 
                context.getOrDefault("aggregates", Collections.emptyList());
            
            for (Map<String, Object> aggregate : aggregates) {
                // 生成聚合根
                @SuppressWarnings("unchecked")
                Map<String, Object> root = (Map<String, Object>) aggregate.get("aggregate_root");
                if (root != null) {
                    codeFiles.add(generateAggregateRoot(root, codeStyle, businessFlows));
                }
                
                // 生成实体
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> entities = (List<Map<String, Object>>) 
                    aggregate.getOrDefault("entities", Collections.emptyList());
                for (Map<String, Object> entity : entities) {
                    codeFiles.add(generateEntity(entity, codeStyle));
                }
                
                // 生成值对象
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> valueObjects = (List<Map<String, Object>>) 
                    aggregate.getOrDefault("value_objects", Collections.emptyList());
                for (Map<String, Object> vo : valueObjects) {
                    codeFiles.add(generateValueObject(vo, codeStyle));
                }
                
                // 生成仓库接口
                if (root != null) {
                    codeFiles.add(generateRepository(root, codeStyle));
                }
            }
        }
        
        // 生成领域事件
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> events = (List<Map<String, Object>>) 
            domainModel.getOrDefault("domain_events", Collections.emptyList());
        for (Map<String, Object> event : events) {
            codeFiles.add(generateDomainEvent(event, codeStyle));
        }
        
        // 生成领域服务
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> services = (List<Map<String, Object>>) 
            domainModel.getOrDefault("domain_services", Collections.emptyList());
        for (Map<String, Object> service : services) {
            codeFiles.add(generateDomainService(service, codeStyle, businessFlows));
        }
        
        result.put("code_files", codeFiles);
        
        // 生成集成说明
        List<String> integrationPoints = generateIntegrationPoints(codeFiles, codebaseScanResult);
        result.put("integration_points", integrationPoints);
        
        // 生成风险提示
        List<String> riskWarnings = generateRiskWarnings(domainModel, codebaseScanResult);
        result.put("risk_warnings", riskWarnings);
        
        // 格式化输出
        result.put("formatted_output", generateFormattedOutput(result));
        
        return result;
    }

    private CodeStyle extractCodeStyle(Map<String, Object> scanResult) {
        CodeStyle style = new CodeStyle();
        
        @SuppressWarnings("unchecked")
        Map<String, Object> packageStructure = (Map<String, Object>) scanResult.get("package_structure");
        if (packageStructure != null) {
            style.basePackage = (String) packageStructure.getOrDefault("base_package", "com.example");
            @SuppressWarnings("unchecked")
            Map<String, String> layerMapping = (Map<String, String>) packageStructure.get("layer_mapping");
            if (layerMapping != null) {
                style.domainPackage = layerMapping.getOrDefault("domain", style.basePackage + ".domain");
            }
        }
        
        @SuppressWarnings("unchecked")
        Map<String, Object> annotationStyle = (Map<String, Object>) scanResult.get("annotation_style");
        if (annotationStyle != null) {
            style.useLombok = Boolean.TRUE.equals(annotationStyle.get("lombok"));
            style.useJpa = Boolean.TRUE.equals(annotationStyle.get("jpa"));
        }
        
        return style;
    }

    private Map<String, Object> generateAggregateRoot(Map<String, Object> root, CodeStyle style, Map<String, Object> businessFlows) {
        String name = (String) root.get("name");
        String idProperty = (String) root.getOrDefault("id_property", name.toLowerCase() + "Id");
        
        StringBuilder code = new StringBuilder();
        
        // 包声明
        code.append("package ").append(style.domainPackage).append(".aggregate;\n\n");
        
        // 导入
        code.append("import java.time.LocalDateTime;\n");
        if (style.useJpa) {
            code.append("import jakarta.persistence.*;\n");
        }
        if (style.useLombok) {
            code.append("import lombok.*;\n");
        }
        code.append("\n");
        
        // 类注解
        if (style.useJpa) {
            code.append("@Entity\n");
            code.append("@Table(name = \"").append(toSnakeCase(name)).append("\")\n");
        }
        if (style.useLombok) {
            code.append("@Getter\n");
            code.append("@NoArgsConstructor(access = AccessLevel.PROTECTED)\n");
        }
        
        // 类声明
        code.append("public class ").append(name).append(" {\n\n");
        
        // ID字段
        if (style.useJpa) {
            code.append("    @Id\n");
            code.append("    @GeneratedValue(strategy = GenerationType.IDENTITY)\n");
        }
        code.append("    private Long ").append(idProperty).append(";\n\n");
        
        // 状态字段
        code.append("    private String status;\n\n");
        
        // 时间字段
        code.append("    private LocalDateTime createdAt;\n\n");
        code.append("    private LocalDateTime updatedAt;\n\n");
        
        // 构造方法
        code.append("    /**\n");
        code.append("     * 创建").append(name).append("实例\n");
        code.append("     * 设计理由：使用工厂方法确保聚合根创建时的业务规则校验\n");
        code.append("     */\n");
        code.append("    public static ").append(name).append(" create(/* 参数 */) {\n");
        code.append("        ").append(name).append(" instance = new ").append(name).append("();\n");
        code.append("        instance.status = \"CREATED\";\n");
        code.append("        instance.createdAt = LocalDateTime.now();\n");
        code.append("        instance.updatedAt = LocalDateTime.now();\n");
        code.append("        // TODO: 触发 ").append(name).append("CreatedEvent\n");
        code.append("        return instance;\n");
        code.append("    }\n\n");
        
        // 业务方法（从业务流程中提取）
        code.append("    /**\n");
        code.append("     * 验证前置条件\n");
        code.append("     * 设计理由：确保业务操作在正确的状态下执行\n");
        code.append("     */\n");
        code.append("    public void validatePrecondition() {\n");
        code.append("        // TODO: 实现前置条件验证逻辑\n");
        code.append("    }\n\n");
        
        code.append("    /**\n");
        code.append("     * 执行更新操作\n");
        code.append("     * 设计理由：聚合根负责维护自身状态的一致性\n");
        code.append("     */\n");
        code.append("    public void update(/* 参数 */) {\n");
        code.append("        validatePrecondition();\n");
        code.append("        this.status = \"UPDATED\";\n");
        code.append("        this.updatedAt = LocalDateTime.now();\n");
        code.append("        // TODO: 触发 ").append(name).append("UpdatedEvent\n");
        code.append("    }\n\n");
        
        // Getter（如果不使用Lombok）
        if (!style.useLombok) {
            code.append("    public Long get").append(capitalize(idProperty)).append("() {\n");
            code.append("        return ").append(idProperty).append(";\n");
            code.append("    }\n\n");
            code.append("    public String getStatus() {\n");
            code.append("        return status;\n");
            code.append("    }\n\n");
        }
        
        code.append("}\n");
        
        Map<String, Object> file = new LinkedHashMap<>();
        file.put("file_name", name + ".java");
        file.put("package_path", style.domainPackage + ".aggregate");
        file.put("type", "AGGREGATE_ROOT");
        file.put("content", code.toString());
        file.put("is_incremental", true);
        
        return file;
    }

    private Map<String, Object> generateEntity(Map<String, Object> entity, CodeStyle style) {
        String name = (String) entity.get("name");
        String idProperty = (String) entity.getOrDefault("id_property", name.toLowerCase() + "Id");
        
        StringBuilder code = new StringBuilder();
        
        code.append("package ").append(style.domainPackage).append(".entity;\n\n");
        
        if (style.useJpa) {
            code.append("import jakarta.persistence.*;\n");
        }
        if (style.useLombok) {
            code.append("import lombok.*;\n");
        }
        code.append("\n");
        
        if (style.useJpa) {
            code.append("@Entity\n");
            code.append("@Table(name = \"").append(toSnakeCase(name)).append("\")\n");
        }
        if (style.useLombok) {
            code.append("@Getter\n@Setter\n");
            code.append("@NoArgsConstructor\n");
        }
        
        code.append("public class ").append(name).append(" {\n\n");
        
        if (style.useJpa) {
            code.append("    @Id\n");
            code.append("    @GeneratedValue(strategy = GenerationType.IDENTITY)\n");
        }
        code.append("    private Long ").append(idProperty).append(";\n\n");
        
        code.append("    // TODO: 添加业务属性\n\n");
        
        code.append("}\n");
        
        Map<String, Object> file = new LinkedHashMap<>();
        file.put("file_name", name + ".java");
        file.put("package_path", style.domainPackage + ".entity");
        file.put("type", "ENTITY");
        file.put("content", code.toString());
        file.put("is_incremental", true);
        
        return file;
    }

    private Map<String, Object> generateValueObject(Map<String, Object> vo, CodeStyle style) {
        String name = (String) vo.get("name");
        String chineseName = (String) vo.getOrDefault("chinese_name", name);
        String immutabilityFeature = (String) vo.getOrDefault("immutability_feature", "不可变对象");
        
        StringBuilder code = new StringBuilder();
        
        code.append("package ").append(style.domainPackage).append(".valueobject;\n\n");
        
        if (style.useJpa) {
            code.append("import jakarta.persistence.Embeddable;\n");
        }
        if (style.useLombok) {
            code.append("import lombok.*;\n");
        }
        code.append("import java.util.Objects;\n\n");
        
        code.append("/**\n");
        code.append(" * ").append(chineseName).append("值对象\n");
        code.append(" * 不可变性特征：").append(immutabilityFeature).append("\n");
        code.append(" */\n");
        
        if (style.useJpa) {
            code.append("@Embeddable\n");
        }
        if (style.useLombok) {
            code.append("@Getter\n");
            code.append("@AllArgsConstructor\n");
            code.append("@NoArgsConstructor(access = AccessLevel.PROTECTED)\n");
        }
        
        code.append("public final class ").append(name).append(" {\n\n");
        
        // 根据值对象类型添加属性
        @SuppressWarnings("unchecked")
        List<String> properties = (List<String>) vo.getOrDefault("properties", Collections.emptyList());
        for (String prop : properties) {
            code.append("    private final String ").append(prop).append(";\n");
        }
        code.append("\n");
        
        // equals方法
        code.append("    @Override\n");
        code.append("    public boolean equals(Object o) {\n");
        code.append("        if (this == o) return true;\n");
        code.append("        if (o == null || getClass() != o.getClass()) return false;\n");
        code.append("        ").append(name).append(" that = (").append(name).append(") o;\n");
        code.append("        return Objects.equals(this.toString(), that.toString());\n");
        code.append("    }\n\n");
        
        // hashCode方法
        code.append("    @Override\n");
        code.append("    public int hashCode() {\n");
        code.append("        return Objects.hash(toString());\n");
        code.append("    }\n\n");
        
        code.append("}\n");
        
        Map<String, Object> file = new LinkedHashMap<>();
        file.put("file_name", name + ".java");
        file.put("package_path", style.domainPackage + ".valueobject");
        file.put("type", "VALUE_OBJECT");
        file.put("content", code.toString());
        file.put("is_incremental", true);
        
        return file;
    }

    private Map<String, Object> generateRepository(Map<String, Object> root, CodeStyle style) {
        String name = (String) root.get("name");
        
        StringBuilder code = new StringBuilder();
        
        code.append("package ").append(style.domainPackage).append(".repository;\n\n");
        code.append("import ").append(style.domainPackage).append(".aggregate.").append(name).append(";\n");
        code.append("import java.util.Optional;\n\n");
        
        code.append("/**\n");
        code.append(" * ").append(name).append("仓库接口\n");
        code.append(" * 设计理由：仓库接口定义在领域层，实现在基础设施层\n");
        code.append(" * 仅提供聚合根级别的操作，不暴露实体级CRUD\n");
        code.append(" */\n");
        code.append("public interface ").append(name).append("Repository {\n\n");
        
        code.append("    /**\n");
        code.append("     * 根据ID查找聚合根\n");
        code.append("     */\n");
        code.append("    Optional<").append(name).append("> findById(Long id);\n\n");
        
        code.append("    /**\n");
        code.append("     * 保存聚合根\n");
        code.append("     */\n");
        code.append("    ").append(name).append(" save(").append(name).append(" aggregate);\n\n");
        
        code.append("    /**\n");
        code.append("     * 删除聚合根\n");
        code.append("     */\n");
        code.append("    void delete(").append(name).append(" aggregate);\n\n");
        
        code.append("}\n");
        
        Map<String, Object> file = new LinkedHashMap<>();
        file.put("file_name", name + "Repository.java");
        file.put("package_path", style.domainPackage + ".repository");
        file.put("type", "REPOSITORY");
        file.put("content", code.toString());
        file.put("is_incremental", true);
        
        return file;
    }

    private Map<String, Object> generateDomainEvent(Map<String, Object> event, CodeStyle style) {
        String name = (String) event.get("name");
        String triggerTiming = (String) event.getOrDefault("trigger_timing", "状态变更后");
        
        StringBuilder code = new StringBuilder();
        
        code.append("package ").append(style.domainPackage).append(".event;\n\n");
        code.append("import java.time.LocalDateTime;\n");
        if (style.useLombok) {
            code.append("import lombok.*;\n");
        }
        code.append("\n");
        
        code.append("/**\n");
        code.append(" * 领域事件：").append(name).append("\n");
        code.append(" * 触发时机：").append(triggerTiming).append("\n");
        code.append(" */\n");
        
        if (style.useLombok) {
            code.append("@Getter\n");
            code.append("@AllArgsConstructor\n");
        }
        
        code.append("public class ").append(name).append(" {\n\n");
        
        code.append("    private final Long aggregateId;\n");
        code.append("    private final LocalDateTime occurredAt;\n\n");
        
        if (!style.useLombok) {
            code.append("    public ").append(name).append("(Long aggregateId) {\n");
            code.append("        this.aggregateId = aggregateId;\n");
            code.append("        this.occurredAt = LocalDateTime.now();\n");
            code.append("    }\n\n");
            
            code.append("    public Long getAggregateId() { return aggregateId; }\n");
            code.append("    public LocalDateTime getOccurredAt() { return occurredAt; }\n");
        }
        
        code.append("}\n");
        
        Map<String, Object> file = new LinkedHashMap<>();
        file.put("file_name", name + ".java");
        file.put("package_path", style.domainPackage + ".event");
        file.put("type", "DOMAIN_EVENT");
        file.put("content", code.toString());
        file.put("is_incremental", true);
        
        return file;
    }

    private Map<String, Object> generateDomainService(Map<String, Object> service, CodeStyle style, Map<String, Object> businessFlows) {
        String name = (String) service.get("name");
        String chineseName = (String) service.getOrDefault("chinese_name", name);
        String justification = (String) service.getOrDefault("justification", "跨聚合业务逻辑");
        
        StringBuilder code = new StringBuilder();
        
        code.append("package ").append(style.domainPackage).append(".service;\n\n");
        code.append("import org.springframework.stereotype.Service;\n\n");
        
        code.append("/**\n");
        code.append(" * 领域服务：").append(chineseName).append("\n");
        code.append(" * 设计理由：").append(justification).append("\n");
        code.append(" */\n");
        code.append("@Service\n");
        code.append("public class ").append(name).append(" {\n\n");
        
        code.append("    /**\n");
        code.append("     * 执行跨聚合协调\n");
        code.append("     * TODO: 实现具体的业务逻辑\n");
        code.append("     */\n");
        code.append("    public void coordinate(/* 参数 */) {\n");
        code.append("        // 实现跨聚合的业务协调逻辑\n");
        code.append("    }\n\n");
        
        code.append("}\n");
        
        Map<String, Object> file = new LinkedHashMap<>();
        file.put("file_name", name + ".java");
        file.put("package_path", style.domainPackage + ".service");
        file.put("type", "DOMAIN_SERVICE");
        file.put("content", code.toString());
        file.put("is_incremental", true);
        
        return file;
    }

    private List<String> generateIntegrationPoints(List<Map<String, Object>> codeFiles, Map<String, Object> scanResult) {
        List<String> points = new ArrayList<>();
        
        for (Map<String, Object> file : codeFiles) {
            String type = (String) file.get("type");
            String fileName = (String) file.get("file_name");
            
            if ("AGGREGATE_ROOT".equals(type)) {
                points.add(String.format("需在ApplicationService中注入%sRepository并调用save()方法持久化聚合根", 
                    fileName.replace(".java", "")));
            } else if ("REPOSITORY".equals(type)) {
                points.add(String.format("需在infrastructure层实现%s接口，可继承Spring Data JPA Repository", 
                    fileName.replace(".java", "")));
            } else if ("DOMAIN_EVENT".equals(type)) {
                points.add(String.format("需配置事件发布器，在聚合根状态变更后发布%s", 
                    fileName.replace(".java", "")));
            }
        }
        
        return points;
    }

    private List<String> generateRiskWarnings(Map<String, Object> domainModel, Map<String, Object> scanResult) {
        List<String> warnings = new ArrayList<>();
        
        // 检查潜在冲突
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> conflicts = (List<Map<String, Object>>) 
            scanResult.getOrDefault("potential_conflicts", Collections.emptyList());
        
        for (Map<String, Object> conflict : conflicts) {
            warnings.add(String.format("⚠️ %s：%s", conflict.get("type"), conflict.get("message")));
        }
        
        // 通用警告
        warnings.add("⚠️ 生成的代码需要人工评审，确保业务逻辑正确性");
        warnings.add("⚠️ 请确保数据库表结构与实体定义匹配");
        
        return warnings;
    }

    private String generateFormattedOutput(Map<String, Object> result) {
        StringBuilder sb = new StringBuilder();
        sb.append("【DDD代码生成结果】\n\n");
        
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> files = (List<Map<String, Object>>) result.get("code_files");
        
        sb.append("## 生成的文件列表\n");
        for (Map<String, Object> file : files) {
            sb.append("- **").append(file.get("file_name")).append("** (")
              .append(file.get("type")).append(")\n");
            sb.append("  路径: ").append(file.get("package_path")).append("\n");
        }
        sb.append("\n");
        
        sb.append("## 集成说明\n");
        @SuppressWarnings("unchecked")
        List<String> integrationPoints = (List<String>) result.get("integration_points");
        for (String point : integrationPoints) {
            sb.append("- ").append(point).append("\n");
        }
        sb.append("\n");
        
        sb.append("## 风险提示\n");
        @SuppressWarnings("unchecked")
        List<String> riskWarnings = (List<String>) result.get("risk_warnings");
        for (String warning : riskWarnings) {
            sb.append("- ").append(warning).append("\n");
        }
        sb.append("\n");
        
        sb.append("---\n");
        sb.append("## 生成的代码\n\n");
        
        for (Map<String, Object> file : files) {
            sb.append("### ").append(file.get("file_name")).append("\n");
            sb.append("```java\n");
            sb.append(file.get("content"));
            sb.append("```\n\n");
        }
        
        return sb.toString();
    }

    private String toSnakeCase(String camelCase) {
        return camelCase.replaceAll("([a-z])([A-Z])", "$1_$2").toLowerCase();
    }

    private String capitalize(String str) {
        if (str == null || str.isEmpty()) return str;
        return str.substring(0, 1).toUpperCase() + str.substring(1);
    }

    /**
     * 代码风格配置内部类
     */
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

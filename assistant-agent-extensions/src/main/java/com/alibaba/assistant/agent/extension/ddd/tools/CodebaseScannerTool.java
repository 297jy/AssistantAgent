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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 代码库扫描器 - DDD阶段三工具。
 *
 * <p>扫描用户提供的现有代码，识别：
 * <ul>
 * <li>已有的领域概念（实体、值对象、聚合根等）</li>
 * <li>包结构和命名约定</li>
 * <li>使用的注解风格（JPA、Spring等）</li>
 * <li>潜在的冲突点</li>
 * </ul>
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
public class CodebaseScannerTool extends AbstractDDDCodeactTool {

    private static final String TOOL_NAME = "codebase_scanner";
    
    private static final String DESCRIPTION = """
            代码库扫描器 - 扫描现有代码识别领域概念和代码风格。
            
            输入：
            - existing_code: 用户提供的现有代码片段
            - new_domain_model: 新设计的领域模型（用于冲突检测）
            
            输出：JSON格式的扫描结果，包含：
            - identified_concepts: 识别到的领域概念
            - package_structure: 包结构分析
            - annotation_style: 注解风格
            - naming_conventions: 命名约定
            - potential_conflicts: 与新模型的潜在冲突
            
            使用场景：DDD阶段三的上下文感知，确保生成的代码与现有代码兼容。
            """;

    private static final String INPUT_SCHEMA = """
            {
                "type": "object",
                "properties": {
                    "existing_code": {
                        "type": "string",
                        "description": "用户提供的现有Java代码片段"
                    },
                    "new_domain_model": {
                        "type": "object",
                        "description": "新设计的领域模型（可选，用于冲突检测）"
                    }
                },
                "required": ["existing_code"]
            }
            """;

    public CodebaseScannerTool() {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA);
    }

    @Override
    public DDDPhase getPhase() {
        return DDDPhase.PHASE_THREE_CODE_GENERATION;
    }

    @Override
    protected String doExecute(Map<String, Object> params, ToolContext toolContext) {
        String existingCode = (String) params.get("existing_code");
        
        if (existingCode == null || existingCode.isBlank()) {
            return buildErrorResponse("existing_code不能为空");
        }

        @SuppressWarnings("unchecked")
        Map<String, Object> newDomainModel = (Map<String, Object>) params.get("new_domain_model");

        logger.info("CodebaseScannerTool#doExecute 扫描现有代码, codeLength={}", existingCode.length());

        Map<String, Object> result = scanCodebase(existingCode, newDomainModel);
        
        return buildSuccessResponse(result);
    }

    private Map<String, Object> scanCodebase(String code, Map<String, Object> newModel) {
        Map<String, Object> result = new LinkedHashMap<>();
        
        // 1. 识别领域概念
        Map<String, Object> concepts = identifyDomainConcepts(code);
        result.put("identified_concepts", concepts);
        
        // 2. 分析包结构
        Map<String, Object> packageStructure = analyzePackageStructure(code);
        result.put("package_structure", packageStructure);
        
        // 3. 识别注解风格
        Map<String, Object> annotationStyle = identifyAnnotationStyle(code);
        result.put("annotation_style", annotationStyle);
        
        // 4. 分析命名约定
        Map<String, Object> namingConventions = analyzeNamingConventions(code);
        result.put("naming_conventions", namingConventions);
        
        // 5. 检测潜在冲突
        if (newModel != null) {
            List<Map<String, Object>> conflicts = detectPotentialConflicts(code, newModel);
            result.put("potential_conflicts", conflicts);
        } else {
            result.put("potential_conflicts", Collections.emptyList());
        }
        
        // 6. 生成集成建议
        result.put("integration_suggestions", generateIntegrationSuggestions(concepts, packageStructure));
        
        return result;
    }

    private Map<String, Object> identifyDomainConcepts(String code) {
        Map<String, Object> concepts = new LinkedHashMap<>();
        
        // 识别实体
        List<Map<String, String>> entities = new ArrayList<>();
        Pattern entityPattern = Pattern.compile("@Entity[\\s\\S]*?public\\s+class\\s+(\\w+)");
        Matcher entityMatcher = entityPattern.matcher(code);
        while (entityMatcher.find()) {
            Map<String, String> entity = new LinkedHashMap<>();
            entity.put("name", entityMatcher.group(1));
            entity.put("type", "ENTITY");
            entity.put("annotation", "@Entity");
            entities.add(entity);
        }
        concepts.put("entities", entities);
        
        // 识别值对象（通常是@Embeddable）
        List<Map<String, String>> valueObjects = new ArrayList<>();
        Pattern voPattern = Pattern.compile("@Embeddable[\\s\\S]*?public\\s+class\\s+(\\w+)");
        Matcher voMatcher = voPattern.matcher(code);
        while (voMatcher.find()) {
            Map<String, String> vo = new LinkedHashMap<>();
            vo.put("name", voMatcher.group(1));
            vo.put("type", "VALUE_OBJECT");
            vo.put("annotation", "@Embeddable");
            valueObjects.add(vo);
        }
        concepts.put("value_objects", valueObjects);
        
        // 识别仓库接口
        List<Map<String, String>> repositories = new ArrayList<>();
        Pattern repoPattern = Pattern.compile("public\\s+interface\\s+(\\w+Repository)");
        Matcher repoMatcher = repoPattern.matcher(code);
        while (repoMatcher.find()) {
            Map<String, String> repo = new LinkedHashMap<>();
            repo.put("name", repoMatcher.group(1));
            repo.put("type", "REPOSITORY");
            repositories.add(repo);
        }
        concepts.put("repositories", repositories);
        
        // 识别领域服务
        List<Map<String, String>> services = new ArrayList<>();
        Pattern servicePattern = Pattern.compile("@Service[\\s\\S]*?public\\s+class\\s+(\\w+Service)");
        Matcher serviceMatcher = servicePattern.matcher(code);
        while (serviceMatcher.find()) {
            Map<String, String> service = new LinkedHashMap<>();
            service.put("name", serviceMatcher.group(1));
            service.put("type", "DOMAIN_SERVICE");
            service.put("annotation", "@Service");
            services.add(service);
        }
        concepts.put("domain_services", services);
        
        // 识别领域事件
        List<Map<String, String>> events = new ArrayList<>();
        Pattern eventPattern = Pattern.compile("public\\s+class\\s+(\\w+Event)\\s+(extends|implements)");
        Matcher eventMatcher = eventPattern.matcher(code);
        while (eventMatcher.find()) {
            Map<String, String> event = new LinkedHashMap<>();
            event.put("name", eventMatcher.group(1));
            event.put("type", "DOMAIN_EVENT");
            events.add(event);
        }
        concepts.put("domain_events", events);
        
        return concepts;
    }

    private Map<String, Object> analyzePackageStructure(String code) {
        Map<String, Object> structure = new LinkedHashMap<>();
        
        // 提取包声明
        Pattern packagePattern = Pattern.compile("package\\s+([\\w.]+);");
        Matcher packageMatcher = packagePattern.matcher(code);
        
        Set<String> packages = new LinkedHashSet<>();
        String basePackage = null;
        
        while (packageMatcher.find()) {
            String pkg = packageMatcher.group(1);
            packages.add(pkg);
            
            if (basePackage == null) {
                basePackage = pkg;
            } else {
                // 找到最短的公共前缀
                basePackage = findCommonPrefix(basePackage, pkg);
            }
        }
        
        structure.put("base_package", basePackage);
        structure.put("all_packages", new ArrayList<>(packages));
        
        // 推断DDD分层结构
        Map<String, String> layerMapping = inferLayerMapping(packages);
        structure.put("layer_mapping", layerMapping);
        
        return structure;
    }

    private String findCommonPrefix(String pkg1, String pkg2) {
        String[] parts1 = pkg1.split("\\.");
        String[] parts2 = pkg2.split("\\.");
        
        StringBuilder common = new StringBuilder();
        int minLen = Math.min(parts1.length, parts2.length);
        
        for (int i = 0; i < minLen; i++) {
            if (parts1[i].equals(parts2[i])) {
                if (common.length() > 0) common.append(".");
                common.append(parts1[i]);
            } else {
                break;
            }
        }
        
        return common.toString();
    }

    private Map<String, String> inferLayerMapping(Set<String> packages) {
        Map<String, String> mapping = new LinkedHashMap<>();
        
        for (String pkg : packages) {
            if (pkg.contains(".domain.") || pkg.endsWith(".domain")) {
                mapping.put("domain", pkg);
            } else if (pkg.contains(".application.") || pkg.endsWith(".application")) {
                mapping.put("application", pkg);
            } else if (pkg.contains(".infrastructure.") || pkg.endsWith(".infrastructure")) {
                mapping.put("infrastructure", pkg);
            } else if (pkg.contains(".interfaces.") || pkg.endsWith(".interfaces") 
                    || pkg.contains(".api.") || pkg.endsWith(".api")) {
                mapping.put("interfaces", pkg);
            }
        }
        
        return mapping;
    }

    private Map<String, Object> identifyAnnotationStyle(String code) {
        Map<String, Object> style = new LinkedHashMap<>();
        
        // JPA注解检测
        boolean usesJpa = code.contains("@Entity") || code.contains("@Table") 
                || code.contains("@Id") || code.contains("@Column");
        style.put("jpa", usesJpa);
        
        // Spring注解检测
        boolean usesSpring = code.contains("@Service") || code.contains("@Repository")
                || code.contains("@Component") || code.contains("@Autowired");
        style.put("spring", usesSpring);
        
        // Lombok检测
        boolean usesLombok = code.contains("@Data") || code.contains("@Getter")
                || code.contains("@Setter") || code.contains("@Builder");
        style.put("lombok", usesLombok);
        
        // DDD注解检测（如果使用了特定的DDD框架）
        boolean usesDddAnnotations = code.contains("@AggregateRoot") 
                || code.contains("@DomainEvent") || code.contains("@ValueObject");
        style.put("ddd_annotations", usesDddAnnotations);
        
        // 生成推荐的注解风格
        List<String> recommendedAnnotations = new ArrayList<>();
        if (usesJpa) recommendedAnnotations.add("JPA (@Entity, @Id, @Column)");
        if (usesSpring) recommendedAnnotations.add("Spring (@Service, @Repository)");
        if (usesLombok) recommendedAnnotations.add("Lombok (@Data, @Builder)");
        style.put("recommended_style", recommendedAnnotations);
        
        return style;
    }

    private Map<String, Object> analyzeNamingConventions(String code) {
        Map<String, Object> conventions = new LinkedHashMap<>();
        
        // 类命名风格
        boolean usesSuffix = code.contains("Repository") || code.contains("Service") 
                || code.contains("Controller") || code.contains("Entity");
        conventions.put("uses_type_suffix", usesSuffix);
        
        // ID字段命名
        Pattern idPattern = Pattern.compile("private\\s+\\w+\\s+(\\w*[Ii]d\\w*)\\s*;");
        Matcher idMatcher = idPattern.matcher(code);
        Set<String> idNamings = new HashSet<>();
        while (idMatcher.find()) {
            idNamings.add(idMatcher.group(1));
        }
        conventions.put("id_naming_samples", new ArrayList<>(idNamings));
        
        // 推断ID命名风格
        String idStyle = "unknown";
        if (idNamings.stream().anyMatch(n -> n.equals("id"))) {
            idStyle = "simple (id)";
        } else if (idNamings.stream().anyMatch(n -> n.matches("\\w+Id"))) {
            idStyle = "prefixed (entityId)";
        }
        conventions.put("id_naming_style", idStyle);
        
        // 时间字段命名
        Pattern timePattern = Pattern.compile("private\\s+\\w+\\s+(\\w*[Tt]ime\\w*|\\w*[Dd]ate\\w*|created\\w*|updated\\w*)\\s*;");
        Matcher timeMatcher = timePattern.matcher(code);
        Set<String> timeNamings = new HashSet<>();
        while (timeMatcher.find()) {
            timeNamings.add(timeMatcher.group(1));
        }
        conventions.put("time_field_samples", new ArrayList<>(timeNamings));
        
        return conventions;
    }

    private List<Map<String, Object>> detectPotentialConflicts(String code, Map<String, Object> newModel) {
        List<Map<String, Object>> conflicts = new ArrayList<>();
        
        // 从新模型中提取概念名称
        Set<String> newConceptNames = extractConceptNames(newModel);
        
        // 从现有代码中提取类名
        Pattern classPattern = Pattern.compile("public\\s+(class|interface|enum)\\s+(\\w+)");
        Matcher classMatcher = classPattern.matcher(code);
        Set<String> existingClasses = new HashSet<>();
        while (classMatcher.find()) {
            existingClasses.add(classMatcher.group(2));
        }
        
        // 检测名称冲突
        for (String newConcept : newConceptNames) {
            if (existingClasses.contains(newConcept)) {
                Map<String, Object> conflict = new LinkedHashMap<>();
                conflict.put("type", "NAME_CONFLICT");
                conflict.put("concept", newConcept);
                conflict.put("message", String.format("新概念[%s]与现有类名冲突", newConcept));
                conflict.put("suggestion", String.format("建议重命名为[%s2]或使用不同的包路径", newConcept));
                conflicts.add(conflict);
            }
        }
        
        return conflicts;
    }

    private Set<String> extractConceptNames(Map<String, Object> model) {
        Set<String> names = new HashSet<>();
        
        // 递归提取所有name字段
        extractNamesRecursive(model, names);
        
        return names;
    }

    private void extractNamesRecursive(Object obj, Set<String> names) {
        if (obj instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> map = (Map<String, Object>) obj;
            for (Map.Entry<String, Object> entry : map.entrySet()) {
                if ("name".equals(entry.getKey()) && entry.getValue() instanceof String) {
                    names.add((String) entry.getValue());
                }
                extractNamesRecursive(entry.getValue(), names);
            }
        } else if (obj instanceof List) {
            for (Object item : (List<?>) obj) {
                extractNamesRecursive(item, names);
            }
        }
    }

    private List<String> generateIntegrationSuggestions(
            Map<String, Object> concepts, 
            Map<String, Object> packageStructure) {
        
        List<String> suggestions = new ArrayList<>();
        
        // 基于包结构的建议
        @SuppressWarnings("unchecked")
        Map<String, String> layerMapping = (Map<String, String>) packageStructure.get("layer_mapping");
        if (layerMapping != null && !layerMapping.isEmpty()) {
            suggestions.add("建议遵循现有的分层结构，将新代码放入对应的包中");
            
            if (layerMapping.containsKey("domain")) {
                suggestions.add(String.format("聚合根、实体、值对象应放入 %s 包", layerMapping.get("domain")));
            }
            if (layerMapping.containsKey("application")) {
                suggestions.add(String.format("应用服务应放入 %s 包", layerMapping.get("application")));
            }
        } else {
            suggestions.add("未检测到明确的DDD分层结构，建议创建标准的domain/application/infrastructure分层");
        }
        
        // 基于已有概念的建议
        @SuppressWarnings("unchecked")
        List<Map<String, String>> entities = (List<Map<String, String>>) concepts.get("entities");
        if (entities != null && !entities.isEmpty()) {
            suggestions.add(String.format("现有代码中已有 %d 个实体，新聚合根应保持一致的风格", entities.size()));
        }
        
        return suggestions;
    }

    @Override
    protected String getInputSchemaJson() {
        return INPUT_SCHEMA;
    }
}

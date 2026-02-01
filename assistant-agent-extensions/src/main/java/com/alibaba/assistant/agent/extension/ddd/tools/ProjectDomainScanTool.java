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

import com.alibaba.assistant.agent.extension.ddd.analyzer.DomainSemanticAnalyzer;
import com.alibaba.assistant.agent.extension.ddd.analyzer.model.DomainComponentSemantics;
import com.alibaba.assistant.agent.extension.ddd.analyzer.model.DomainModelSemantics;
import com.alibaba.assistant.agent.extension.ddd.scanner.ProjectDomainScanner;
import com.alibaba.assistant.agent.extension.ddd.scanner.model.DomainScanResult;
import com.alibaba.assistant.agent.extension.ddd.scanner.model.ScanOptions;
import com.alibaba.assistant.agent.extension.ddd.scanner.model.ScannedDomainComponent;
import com.alibaba.assistant.agent.extension.ddd.store.DomainKnowledgeStore;
import org.springframework.ai.chat.model.ToolContext;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 项目领域扫描工具。
 *
 * <p>扫描指定项目目录，识别现有的DDD领域组件（聚合根、实体、值对象、领域服务、领域事件等），
 * 并通过LLM进行语义分析后存入向量数据库。用于在现有项目基础上进行领域建模迭代。
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
public class ProjectDomainScanTool extends AbstractDDDCodeactTool {

    private static final String TOOL_NAME = "project_domain_scanner";
    
    private static final String DESCRIPTION = """
            项目领域扫描器 - 扫描指定项目目录，识别现有的DDD领域组件并进行语义分析。
            
            功能：
            1. 扫描项目目录，识别聚合根、实体、值对象、领域服务、领域事件等DDD组件
            2. 使用LLM对每个组件进行语义分析，提取业务含义
            3. 将分析结果存入向量数据库，支持后续语义检索
            
            输入：
            - project_path: 项目根目录路径（必填）
            - project_id: 项目标识符（必填，用于在向量数据库中区分不同项目）
            - include_packages: 要扫描的包路径模式列表（可选）
            - exclude_packages: 要排除的包路径模式列表（可选）
            - scan_mode: 扫描模式 - quick/default/full（可选，默认default）
            - skip_analysis: 是否跳过LLM语义分析（可选，默认false）
            
            输出：扫描结果摘要，包含识别到的组件统计和关键组件列表
            
            使用场景：在开始领域建模之前，先扫描现有项目了解已有的领域模型。
            """;

    private static final String INPUT_SCHEMA = """
            {
                "type": "object",
                "properties": {
                    "project_path": {
                        "type": "string",
                        "description": "项目根目录的绝对路径"
                    },
                    "project_id": {
                        "type": "string",
                        "description": "项目唯一标识符，用于在向量数据库中区分不同项目"
                    },
                    "include_packages": {
                        "type": "array",
                        "items": {"type": "string"},
                        "description": "要扫描的包路径模式，如 ['com.example.order', 'com.example.inventory']"
                    },
                    "exclude_packages": {
                        "type": "array",
                        "items": {"type": "string"},
                        "description": "要排除的包路径模式"
                    },
                    "scan_mode": {
                        "type": "string",
                        "enum": ["quick", "default", "full"],
                        "description": "扫描模式：quick-快速扫描，default-默认扫描，full-完整扫描"
                    },
                    "skip_analysis": {
                        "type": "boolean",
                        "description": "是否跳过LLM语义分析，默认false"
                    }
                },
                "required": ["project_path", "project_id"]
            }
            """;

    private final ProjectDomainScanner scanner;
    private final DomainSemanticAnalyzer analyzer;
    private final DomainKnowledgeStore store;

    public ProjectDomainScanTool(ProjectDomainScanner scanner, 
                                  DomainSemanticAnalyzer analyzer, 
                                  DomainKnowledgeStore store) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA);
        this.scanner = scanner;
        this.analyzer = analyzer;
        this.store = store;
    }

    @Override
    public DDDPhase getPhase() {
        // 这是一个预处理工具，可以在任何阶段使用
        return DDDPhase.PHASE_ONE_DOMAIN_MODELING;
    }

    @Override
    protected String doExecute(Map<String, Object> params, ToolContext toolContext) {
        String projectPath = (String) params.get("project_path");
        String projectId = (String) params.get("project_id");
        
        if (projectPath == null || projectPath.isBlank()) {
            return buildErrorResponse("project_path不能为空");
        }
        if (projectId == null || projectId.isBlank()) {
            return buildErrorResponse("project_id不能为空");
        }

        logger.info("ProjectDomainScanTool#doExecute 开始扫描项目: path={}, id={}", projectPath, projectId);

        try {
            // 构建扫描选项
            ScanOptions options = buildScanOptions(params);
            
            // 执行扫描
            Path path = Paths.get(projectPath);
            DomainScanResult scanResult = scanner.scan(path, options);
            scanResult.setProjectId(projectId);
            
            // 检查是否跳过分析
            boolean skipAnalysis = Boolean.TRUE.equals(params.get("skip_analysis"));
            
            List<DomainComponentSemantics> semanticsList;
            if (skipAnalysis) {
                // 只进行基本的语义信息构建
                semanticsList = buildBasicSemantics(scanResult);
            } else {
                // 执行LLM语义分析
                DomainModelSemantics modelSemantics = analyzer.analyzeAll(scanResult);
                semanticsList = modelSemantics.getComponents();
            }
            
            // 存入向量数据库
            if (!semanticsList.isEmpty()) {
                // 先删除项目旧数据
                store.deleteByProject(projectId);
                // 存储新数据
                store.storeAll(semanticsList);
            }
            
            // 构建响应
            Map<String, Object> result = buildResponse(scanResult, semanticsList);
            
            logger.info("ProjectDomainScanTool#doExecute 扫描完成: 组件数={}", semanticsList.size());
            
            return buildSuccessResponse(result);
            
        } catch (Exception e) {
            logger.error("ProjectDomainScanTool#doExecute 扫描失败", e);
            return buildErrorResponse("扫描失败: " + e.getMessage());
        }
    }

    private ScanOptions buildScanOptions(Map<String, Object> params) {
        String scanMode = (String) params.getOrDefault("scan_mode", "default");
        
        ScanOptions options;
        switch (scanMode) {
            case "quick":
                options = ScanOptions.quickScan();
                break;
            case "full":
                options = ScanOptions.fullScan();
                break;
            default:
                options = ScanOptions.defaultOptions();
        }

        // 设置包含模式
        @SuppressWarnings("unchecked")
        List<String> includePackages = (List<String>) params.get("include_packages");
        if (includePackages != null && !includePackages.isEmpty()) {
            options.setIncludePatterns(includePackages);
        }

        // 设置排除模式
        @SuppressWarnings("unchecked")
        List<String> excludePackages = (List<String>) params.get("exclude_packages");
        if (excludePackages != null && !excludePackages.isEmpty()) {
            List<String> existing = new ArrayList<>(options.getExcludePatterns());
            existing.addAll(excludePackages);
            options.setExcludePatterns(existing);
        }

        return options;
    }

    private List<DomainComponentSemantics> buildBasicSemantics(DomainScanResult scanResult) {
        List<DomainComponentSemantics> semanticsList = new ArrayList<>();
        
        for (ScannedDomainComponent component : scanResult.getAllComponents()) {
            DomainComponentSemantics semantics = DomainComponentSemantics.builder()
                    .componentId(UUID.randomUUID().toString())
                    .className(component.getClassName())
                    .fullyQualifiedName(component.getFullyQualifiedName())
                    .packageName(component.getPackageName())
                    .type(component.getType())
                    .projectId(scanResult.getProjectId())
                    .filePath(component.getFilePath() != null ? component.getFilePath().toString() : null)
                    .annotations(component.getAnnotations())
                    .sourceCodeHash(component.getSourceCodeHash())
                    .businessDescription("待分析 - " + component.getClassName())
                    .domainContext(inferDomainContext(component))
                    .build();
            
            semantics.generateEmbeddingText();
            semanticsList.add(semantics);
        }
        
        return semanticsList;
    }

    private String inferDomainContext(ScannedDomainComponent component) {
        if (component.getPackageName() == null) return "未知";
        
        String[] parts = component.getPackageName().split("\\.");
        for (int i = parts.length - 1; i >= 0; i--) {
            String part = parts[i];
            if (!part.equals("domain") && !part.equals("model") && !part.equals("entity") &&
                !part.equals("vo") && !part.equals("event") && !part.equals("service") &&
                !part.equals("repository") && !part.equals("aggregate")) {
                return capitalize(part);
            }
        }
        
        return "默认上下文";
    }

    private String capitalize(String str) {
        if (str == null || str.isEmpty()) return str;
        return str.substring(0, 1).toUpperCase() + str.substring(1);
    }

    private Map<String, Object> buildResponse(DomainScanResult scanResult, 
                                               List<DomainComponentSemantics> semanticsList) {
        Map<String, Object> result = new LinkedHashMap<>();
        
        // 基本统计
        result.put("project_path", scanResult.getProjectPath().toString());
        result.put("project_id", scanResult.getProjectId());
        result.put("scan_time", scanResult.getScanTime().toString());
        
        // 组件统计
        Map<String, Object> statistics = new LinkedHashMap<>();
        statistics.put("total_components", scanResult.getTotalComponentCount());
        statistics.put("aggregate_roots", scanResult.getAggregateRoots().size());
        statistics.put("entities", scanResult.getEntities().size());
        statistics.put("value_objects", scanResult.getValueObjects().size());
        statistics.put("domain_services", scanResult.getDomainServices().size());
        statistics.put("domain_events", scanResult.getDomainEvents().size());
        statistics.put("repositories", scanResult.getRepositories().size());
        statistics.put("application_services", scanResult.getApplicationServices().size());
        result.put("statistics", statistics);
        
        // 包结构信息
        if (scanResult.getPackageStructure() != null) {
            Map<String, Object> packageInfo = new LinkedHashMap<>();
            packageInfo.put("base_package", scanResult.getPackageStructure().getBasePackage());
            packageInfo.put("architecture_style", scanResult.getPackageStructure().getArchitectureStyle().getDescription());
            packageInfo.put("layer_mapping", scanResult.getPackageStructure().getLayerMapping());
            result.put("package_structure", packageInfo);
        }
        
        // 代码风格
        if (scanResult.getCodeStyle() != null) {
            Map<String, Object> codeStyle = new LinkedHashMap<>();
            codeStyle.put("uses_lombok", scanResult.getCodeStyle().isUsesLombok());
            codeStyle.put("uses_jpa", scanResult.getCodeStyle().isUsesJpa());
            codeStyle.put("uses_spring", scanResult.getCodeStyle().isUsesSpring());
            codeStyle.put("uses_ddd_annotations", scanResult.getCodeStyle().isUsesDddAnnotations());
            result.put("code_style", codeStyle);
        }
        
        // 关键组件列表（按类型分组）
        Map<String, List<Map<String, String>>> componentsByType = new LinkedHashMap<>();
        
        if (!scanResult.getAggregateRoots().isEmpty()) {
            componentsByType.put("aggregate_roots", formatComponents(scanResult.getAggregateRoots()));
        }
        if (!scanResult.getEntities().isEmpty()) {
            componentsByType.put("entities", formatComponents(scanResult.getEntities()));
        }
        if (!scanResult.getValueObjects().isEmpty()) {
            componentsByType.put("value_objects", formatComponents(scanResult.getValueObjects()));
        }
        if (!scanResult.getDomainServices().isEmpty()) {
            componentsByType.put("domain_services", formatComponents(scanResult.getDomainServices()));
        }
        if (!scanResult.getDomainEvents().isEmpty()) {
            componentsByType.put("domain_events", formatComponents(scanResult.getDomainEvents()));
        }
        if (!scanResult.getRepositories().isEmpty()) {
            componentsByType.put("repositories", formatComponents(scanResult.getRepositories()));
        }
        
        result.put("components", componentsByType);
        
        // 识别出的限界上下文
        Set<String> contexts = semanticsList.stream()
                .map(DomainComponentSemantics::getDomainContext)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        result.put("bounded_contexts", contexts);
        
        // 向量数据库存储状态
        result.put("stored_to_vector_db", true);
        result.put("stored_count", semanticsList.size());
        
        // 使用建议
        List<String> suggestions = new ArrayList<>();
        if (scanResult.getAggregateRoots().isEmpty()) {
            suggestions.add("未检测到聚合根，建议检查是否使用了DDD注解或命名约定");
        }
        if (scanResult.getDomainEvents().isEmpty()) {
            suggestions.add("未检测到领域事件，建议在核心业务流程中添加领域事件");
        }
        if (!contexts.isEmpty()) {
            suggestions.add(String.format("识别出 %d 个限界上下文，后续建模时可参考现有边界", contexts.size()));
        }
        result.put("suggestions", suggestions);
        
        return result;
    }

    private List<Map<String, String>> formatComponents(List<ScannedDomainComponent> components) {
        return components.stream()
                .limit(20) // 限制返回数量
                .map(c -> {
                    Map<String, String> info = new LinkedHashMap<>();
                    info.put("name", c.getClassName());
                    info.put("package", c.getPackageName());
                    info.put("detection", c.getDetectionMethod().getDescription());
                    return info;
                })
                .collect(Collectors.toList());
    }

    @Override
    protected String getInputSchemaJson() {
        return INPUT_SCHEMA;
    }
}

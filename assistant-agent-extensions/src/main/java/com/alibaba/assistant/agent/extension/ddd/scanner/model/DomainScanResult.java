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
package com.alibaba.assistant.agent.extension.ddd.scanner.model;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 项目扫描结果。
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
public class DomainScanResult {

    /**
     * 项目路径
     */
    private Path projectPath;
    
    /**
     * 项目ID
     */
    private String projectId;
    
    /**
     * 扫描时间
     */
    private LocalDateTime scanTime = LocalDateTime.now();
    
    /**
     * 聚合根列表
     */
    private List<ScannedDomainComponent> aggregateRoots = new ArrayList<>();
    
    /**
     * 实体列表
     */
    private List<ScannedDomainComponent> entities = new ArrayList<>();
    
    /**
     * 值对象列表
     */
    private List<ScannedDomainComponent> valueObjects = new ArrayList<>();
    
    /**
     * 领域服务列表
     */
    private List<ScannedDomainComponent> domainServices = new ArrayList<>();
    
    /**
     * 领域事件列表
     */
    private List<ScannedDomainComponent> domainEvents = new ArrayList<>();
    
    /**
     * 仓库接口列表
     */
    private List<ScannedDomainComponent> repositories = new ArrayList<>();
    
    /**
     * 应用服务列表
     */
    private List<ScannedDomainComponent> applicationServices = new ArrayList<>();
    
    /**
     * 包结构信息
     */
    private PackageStructure packageStructure;
    
    /**
     * 扫描统计信息
     */
    private ScanStatistics statistics = new ScanStatistics();
    
    /**
     * 检测到的代码风格
     */
    private CodeStyleInfo codeStyle = new CodeStyleInfo();

    /**
     * 扫描统计信息
     */
    public static class ScanStatistics {
        private int totalFilesScanned;
        private int javaFilesScanned;
        private int componentsDetected;
        private long scanDurationMs;
        private Map<DomainComponentType, Integer> componentCountByType = new HashMap<>();

        public int getTotalFilesScanned() {
            return totalFilesScanned;
        }

        public void setTotalFilesScanned(int totalFilesScanned) {
            this.totalFilesScanned = totalFilesScanned;
        }

        public int getJavaFilesScanned() {
            return javaFilesScanned;
        }

        public void setJavaFilesScanned(int javaFilesScanned) {
            this.javaFilesScanned = javaFilesScanned;
        }

        public int getComponentsDetected() {
            return componentsDetected;
        }

        public void setComponentsDetected(int componentsDetected) {
            this.componentsDetected = componentsDetected;
        }

        public long getScanDurationMs() {
            return scanDurationMs;
        }

        public void setScanDurationMs(long scanDurationMs) {
            this.scanDurationMs = scanDurationMs;
        }

        public Map<DomainComponentType, Integer> getComponentCountByType() {
            return componentCountByType;
        }

        public void setComponentCountByType(Map<DomainComponentType, Integer> componentCountByType) {
            this.componentCountByType = componentCountByType;
        }
    }

    /**
     * 代码风格信息
     */
    public static class CodeStyleInfo {
        private boolean usesLombok;
        private boolean usesJpa;
        private boolean usesSpring;
        private boolean usesDddAnnotations;
        private String idNamingStyle;
        private List<String> commonAnnotations = new ArrayList<>();

        public boolean isUsesLombok() {
            return usesLombok;
        }

        public void setUsesLombok(boolean usesLombok) {
            this.usesLombok = usesLombok;
        }

        public boolean isUsesJpa() {
            return usesJpa;
        }

        public void setUsesJpa(boolean usesJpa) {
            this.usesJpa = usesJpa;
        }

        public boolean isUsesSpring() {
            return usesSpring;
        }

        public void setUsesSpring(boolean usesSpring) {
            this.usesSpring = usesSpring;
        }

        public boolean isUsesDddAnnotations() {
            return usesDddAnnotations;
        }

        public void setUsesDddAnnotations(boolean usesDddAnnotations) {
            this.usesDddAnnotations = usesDddAnnotations;
        }

        public String getIdNamingStyle() {
            return idNamingStyle;
        }

        public void setIdNamingStyle(String idNamingStyle) {
            this.idNamingStyle = idNamingStyle;
        }

        public List<String> getCommonAnnotations() {
            return commonAnnotations;
        }

        public void setCommonAnnotations(List<String> commonAnnotations) {
            this.commonAnnotations = commonAnnotations;
        }
    }

    // ============ 便捷方法 ============

    /**
     * 获取所有扫描到的组件
     */
    public List<ScannedDomainComponent> getAllComponents() {
        List<ScannedDomainComponent> all = new ArrayList<>();
        all.addAll(aggregateRoots);
        all.addAll(entities);
        all.addAll(valueObjects);
        all.addAll(domainServices);
        all.addAll(domainEvents);
        all.addAll(repositories);
        all.addAll(applicationServices);
        return all;
    }

    /**
     * 按类型获取组件列表
     */
    public List<ScannedDomainComponent> getComponentsByType(DomainComponentType type) {
        return switch (type) {
            case AGGREGATE_ROOT -> aggregateRoots;
            case ENTITY -> entities;
            case VALUE_OBJECT -> valueObjects;
            case DOMAIN_SERVICE -> domainServices;
            case DOMAIN_EVENT -> domainEvents;
            case REPOSITORY -> repositories;
            case APPLICATION_SERVICE -> applicationServices;
            default -> new ArrayList<>();
        };
    }

    /**
     * 添加组件到对应列表
     */
    public void addComponent(ScannedDomainComponent component) {
        switch (component.getType()) {
            case AGGREGATE_ROOT -> aggregateRoots.add(component);
            case ENTITY -> entities.add(component);
            case VALUE_OBJECT -> valueObjects.add(component);
            case DOMAIN_SERVICE -> domainServices.add(component);
            case DOMAIN_EVENT -> domainEvents.add(component);
            case REPOSITORY -> repositories.add(component);
            case APPLICATION_SERVICE -> applicationServices.add(component);
            default -> { }
        }
    }

    /**
     * 根据类名查找组件
     */
    public ScannedDomainComponent findByClassName(String className) {
        return getAllComponents().stream()
                .filter(c -> c.getClassName().equals(className))
                .findFirst()
                .orElse(null);
    }

    /**
     * 根据全限定名查找组件
     */
    public ScannedDomainComponent findByFullyQualifiedName(String fqn) {
        return getAllComponents().stream()
                .filter(c -> fqn.equals(c.getFullyQualifiedName()))
                .findFirst()
                .orElse(null);
    }

    /**
     * 获取组件总数
     */
    public int getTotalComponentCount() {
        return aggregateRoots.size() + entities.size() + valueObjects.size() +
               domainServices.size() + domainEvents.size() + repositories.size() +
               applicationServices.size();
    }

    /**
     * 生成扫描摘要
     */
    public String generateSummary() {
        StringBuilder sb = new StringBuilder();
        sb.append("=== 项目领域扫描结果 ===\n");
        sb.append(String.format("项目路径: %s\n", projectPath));
        sb.append(String.format("扫描时间: %s\n", scanTime));
        sb.append(String.format("组件总数: %d\n", getTotalComponentCount()));
        sb.append("\n组件分布:\n");
        sb.append(String.format("  - 聚合根: %d\n", aggregateRoots.size()));
        sb.append(String.format("  - 实体: %d\n", entities.size()));
        sb.append(String.format("  - 值对象: %d\n", valueObjects.size()));
        sb.append(String.format("  - 领域服务: %d\n", domainServices.size()));
        sb.append(String.format("  - 领域事件: %d\n", domainEvents.size()));
        sb.append(String.format("  - 仓库: %d\n", repositories.size()));
        sb.append(String.format("  - 应用服务: %d\n", applicationServices.size()));
        
        if (packageStructure != null) {
            sb.append(String.format("\n基础包: %s\n", packageStructure.getBasePackage()));
            sb.append(String.format("架构风格: %s\n", packageStructure.getArchitectureStyle().getDescription()));
        }
        
        return sb.toString();
    }

    // ============ Getters and Setters ============

    public Path getProjectPath() {
        return projectPath;
    }

    public void setProjectPath(Path projectPath) {
        this.projectPath = projectPath;
    }

    public String getProjectId() {
        return projectId;
    }

    public void setProjectId(String projectId) {
        this.projectId = projectId;
    }

    public LocalDateTime getScanTime() {
        return scanTime;
    }

    public void setScanTime(LocalDateTime scanTime) {
        this.scanTime = scanTime;
    }

    public List<ScannedDomainComponent> getAggregateRoots() {
        return aggregateRoots;
    }

    public void setAggregateRoots(List<ScannedDomainComponent> aggregateRoots) {
        this.aggregateRoots = aggregateRoots;
    }

    public List<ScannedDomainComponent> getEntities() {
        return entities;
    }

    public void setEntities(List<ScannedDomainComponent> entities) {
        this.entities = entities;
    }

    public List<ScannedDomainComponent> getValueObjects() {
        return valueObjects;
    }

    public void setValueObjects(List<ScannedDomainComponent> valueObjects) {
        this.valueObjects = valueObjects;
    }

    public List<ScannedDomainComponent> getDomainServices() {
        return domainServices;
    }

    public void setDomainServices(List<ScannedDomainComponent> domainServices) {
        this.domainServices = domainServices;
    }

    public List<ScannedDomainComponent> getDomainEvents() {
        return domainEvents;
    }

    public void setDomainEvents(List<ScannedDomainComponent> domainEvents) {
        this.domainEvents = domainEvents;
    }

    public List<ScannedDomainComponent> getRepositories() {
        return repositories;
    }

    public void setRepositories(List<ScannedDomainComponent> repositories) {
        this.repositories = repositories;
    }

    public List<ScannedDomainComponent> getApplicationServices() {
        return applicationServices;
    }

    public void setApplicationServices(List<ScannedDomainComponent> applicationServices) {
        this.applicationServices = applicationServices;
    }

    public PackageStructure getPackageStructure() {
        return packageStructure;
    }

    public void setPackageStructure(PackageStructure packageStructure) {
        this.packageStructure = packageStructure;
    }

    public ScanStatistics getStatistics() {
        return statistics;
    }

    public void setStatistics(ScanStatistics statistics) {
        this.statistics = statistics;
    }

    public CodeStyleInfo getCodeStyle() {
        return codeStyle;
    }

    public void setCodeStyle(CodeStyleInfo codeStyle) {
        this.codeStyle = codeStyle;
    }
}

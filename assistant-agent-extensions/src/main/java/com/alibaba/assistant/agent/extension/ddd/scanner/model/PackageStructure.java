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

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 项目包结构信息。
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
public class PackageStructure {

    /**
     * 基础包名
     */
    private String basePackage;
    
    /**
     * 所有包名集合
     */
    private Set<String> allPackages = new HashSet<>();
    
    /**
     * DDD分层映射 (domain -> com.example.order.domain)
     */
    private Map<String, String> layerMapping = new HashMap<>();
    
    /**
     * 模块映射 (order -> com.example.order)
     */
    private Map<String, String> moduleMapping = new HashMap<>();
    
    /**
     * 检测到的DDD架构风格
     */
    private DDDArchitectureStyle architectureStyle = DDDArchitectureStyle.UNKNOWN;

    /**
     * DDD架构风格枚举
     */
    public enum DDDArchitectureStyle {
        /**
         * 分层架构 (interfaces/application/domain/infrastructure)
         */
        LAYERED("分层架构"),
        
        /**
         * 六边形架构 (ports-and-adapters)
         */
        HEXAGONAL("六边形架构"),
        
        /**
         * 洋葱架构
         */
        ONION("洋葱架构"),
        
        /**
         * CQRS架构
         */
        CQRS("CQRS架构"),
        
        /**
         * 未知/混合
         */
        UNKNOWN("未知");

        private final String description;

        DDDArchitectureStyle(String description) {
            this.description = description;
        }

        public String getDescription() {
            return description;
        }
    }

    // ============ Builder ============

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private final PackageStructure instance = new PackageStructure();

        public Builder basePackage(String basePackage) {
            instance.basePackage = basePackage;
            return this;
        }

        public Builder allPackages(Set<String> allPackages) {
            instance.allPackages = allPackages != null ? allPackages : new HashSet<>();
            return this;
        }

        public Builder addPackage(String packageName) {
            instance.allPackages.add(packageName);
            return this;
        }

        public Builder layerMapping(Map<String, String> layerMapping) {
            instance.layerMapping = layerMapping != null ? layerMapping : new HashMap<>();
            return this;
        }

        public Builder addLayerMapping(String layer, String packageName) {
            instance.layerMapping.put(layer, packageName);
            return this;
        }

        public Builder moduleMapping(Map<String, String> moduleMapping) {
            instance.moduleMapping = moduleMapping != null ? moduleMapping : new HashMap<>();
            return this;
        }

        public Builder addModuleMapping(String module, String packageName) {
            instance.moduleMapping.put(module, packageName);
            return this;
        }

        public Builder architectureStyle(DDDArchitectureStyle style) {
            instance.architectureStyle = style;
            return this;
        }

        public PackageStructure build() {
            return instance;
        }
    }

    // ============ Getters and Setters ============

    public String getBasePackage() {
        return basePackage;
    }

    public void setBasePackage(String basePackage) {
        this.basePackage = basePackage;
    }

    public Set<String> getAllPackages() {
        return allPackages;
    }

    public void setAllPackages(Set<String> allPackages) {
        this.allPackages = allPackages;
    }

    public Map<String, String> getLayerMapping() {
        return layerMapping;
    }

    public void setLayerMapping(Map<String, String> layerMapping) {
        this.layerMapping = layerMapping;
    }

    public Map<String, String> getModuleMapping() {
        return moduleMapping;
    }

    public void setModuleMapping(Map<String, String> moduleMapping) {
        this.moduleMapping = moduleMapping;
    }

    public DDDArchitectureStyle getArchitectureStyle() {
        return architectureStyle;
    }

    public void setArchitectureStyle(DDDArchitectureStyle architectureStyle) {
        this.architectureStyle = architectureStyle;
    }

    /**
     * 获取指定层的包名
     */
    public String getPackageForLayer(String layer) {
        return layerMapping.get(layer);
    }

    /**
     * 推断新组件应该放在哪个包
     */
    public String suggestPackageFor(DomainComponentType componentType, String moduleName) {
        String modulePackage = moduleMapping.getOrDefault(moduleName, basePackage);
        
        String layerSuffix = switch (componentType) {
            case AGGREGATE_ROOT, ENTITY, VALUE_OBJECT -> "domain.model";
            case DOMAIN_SERVICE -> "domain.service";
            case DOMAIN_EVENT -> "domain.event";
            case REPOSITORY -> "domain.repository";
            case APPLICATION_SERVICE -> "application";
            case FACTORY -> "domain.factory";
            case SPECIFICATION -> "domain.specification";
            default -> "domain";
        };
        
        return modulePackage + "." + layerSuffix;
    }

    @Override
    public String toString() {
        return String.format("PackageStructure{basePackage='%s', style=%s, packages=%d, layers=%d}",
                basePackage, architectureStyle, allPackages.size(), layerMapping.size());
    }
}

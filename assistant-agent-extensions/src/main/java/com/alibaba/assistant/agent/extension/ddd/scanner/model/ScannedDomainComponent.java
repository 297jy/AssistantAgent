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
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 扫描到的领域组件信息。
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
public class ScannedDomainComponent {

    /**
     * 类的简单名称
     */
    private String className;
    
    /**
     * 类的全限定名
     */
    private String fullyQualifiedName;
    
    /**
     * 包名
     */
    private String packageName;
    
    /**
     * 文件路径
     */
    private Path filePath;
    
    /**
     * 源代码内容
     */
    private String sourceCode;
    
    /**
     * 组件类型
     */
    private DomainComponentType type;
    
    /**
     * 使用的注解列表
     */
    private List<String> annotations = new ArrayList<>();
    
    /**
     * 识别方式
     */
    private DetectionMethod detectionMethod;
    
    /**
     * 识别置信度 (0.0 - 1.0)
     */
    private double confidence = 1.0;
    
    /**
     * 继承的父类
     */
    private String superClass;
    
    /**
     * 实现的接口列表
     */
    private List<String> interfaces = new ArrayList<>();
    
    /**
     * 字段列表
     */
    private List<FieldInfo> fields = new ArrayList<>();
    
    /**
     * 方法列表
     */
    private List<MethodInfo> methods = new ArrayList<>();
    
    /**
     * 源码哈希值（用于检测变更）
     */
    private String sourceCodeHash;

    // ============ Builder ============

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private final ScannedDomainComponent instance = new ScannedDomainComponent();

        public Builder className(String className) {
            instance.className = className;
            return this;
        }

        public Builder fullyQualifiedName(String fullyQualifiedName) {
            instance.fullyQualifiedName = fullyQualifiedName;
            return this;
        }

        public Builder packageName(String packageName) {
            instance.packageName = packageName;
            return this;
        }

        public Builder filePath(Path filePath) {
            instance.filePath = filePath;
            return this;
        }

        public Builder sourceCode(String sourceCode) {
            instance.sourceCode = sourceCode;
            return this;
        }

        public Builder type(DomainComponentType type) {
            instance.type = type;
            return this;
        }

        public Builder annotations(List<String> annotations) {
            instance.annotations = annotations != null ? annotations : new ArrayList<>();
            return this;
        }

        public Builder addAnnotation(String annotation) {
            instance.annotations.add(annotation);
            return this;
        }

        public Builder detectionMethod(DetectionMethod detectionMethod) {
            instance.detectionMethod = detectionMethod;
            return this;
        }

        public Builder confidence(double confidence) {
            instance.confidence = confidence;
            return this;
        }

        public Builder superClass(String superClass) {
            instance.superClass = superClass;
            return this;
        }

        public Builder interfaces(List<String> interfaces) {
            instance.interfaces = interfaces != null ? interfaces : new ArrayList<>();
            return this;
        }

        public Builder fields(List<FieldInfo> fields) {
            instance.fields = fields != null ? fields : new ArrayList<>();
            return this;
        }

        public Builder methods(List<MethodInfo> methods) {
            instance.methods = methods != null ? methods : new ArrayList<>();
            return this;
        }

        public Builder sourceCodeHash(String sourceCodeHash) {
            instance.sourceCodeHash = sourceCodeHash;
            return this;
        }

        public ScannedDomainComponent build() {
            Objects.requireNonNull(instance.className, "className is required");
            Objects.requireNonNull(instance.type, "type is required");
            return instance;
        }
    }

    // ============ Inner Classes ============

    /**
     * 字段信息
     */
    public static class FieldInfo {
        private String name;
        private String type;
        private List<String> annotations = new ArrayList<>();
        private boolean isId;

        public FieldInfo() {}

        public FieldInfo(String name, String type) {
            this.name = name;
            this.type = type;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getType() {
            return type;
        }

        public void setType(String type) {
            this.type = type;
        }

        public List<String> getAnnotations() {
            return annotations;
        }

        public void setAnnotations(List<String> annotations) {
            this.annotations = annotations;
        }

        public boolean isId() {
            return isId;
        }

        public void setId(boolean id) {
            isId = id;
        }
    }

    /**
     * 方法信息
     */
    public static class MethodInfo {
        private String name;
        private String returnType;
        private List<String> parameterTypes = new ArrayList<>();
        private List<String> annotations = new ArrayList<>();
        private boolean isPublic;

        public MethodInfo() {}

        public MethodInfo(String name, String returnType) {
            this.name = name;
            this.returnType = returnType;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getReturnType() {
            return returnType;
        }

        public void setReturnType(String returnType) {
            this.returnType = returnType;
        }

        public List<String> getParameterTypes() {
            return parameterTypes;
        }

        public void setParameterTypes(List<String> parameterTypes) {
            this.parameterTypes = parameterTypes;
        }

        public List<String> getAnnotations() {
            return annotations;
        }

        public void setAnnotations(List<String> annotations) {
            this.annotations = annotations;
        }

        public boolean isPublic() {
            return isPublic;
        }

        public void setPublic(boolean isPublic) {
            this.isPublic = isPublic;
        }
    }

    // ============ Getters and Setters ============

    public String getClassName() {
        return className;
    }

    public void setClassName(String className) {
        this.className = className;
    }

    public String getFullyQualifiedName() {
        return fullyQualifiedName;
    }

    public void setFullyQualifiedName(String fullyQualifiedName) {
        this.fullyQualifiedName = fullyQualifiedName;
    }

    public String getPackageName() {
        return packageName;
    }

    public void setPackageName(String packageName) {
        this.packageName = packageName;
    }

    public Path getFilePath() {
        return filePath;
    }

    public void setFilePath(Path filePath) {
        this.filePath = filePath;
    }

    public String getSourceCode() {
        return sourceCode;
    }

    public void setSourceCode(String sourceCode) {
        this.sourceCode = sourceCode;
    }

    public DomainComponentType getType() {
        return type;
    }

    public void setType(DomainComponentType type) {
        this.type = type;
    }

    public List<String> getAnnotations() {
        return annotations;
    }

    public void setAnnotations(List<String> annotations) {
        this.annotations = annotations;
    }

    public DetectionMethod getDetectionMethod() {
        return detectionMethod;
    }

    public void setDetectionMethod(DetectionMethod detectionMethod) {
        this.detectionMethod = detectionMethod;
    }

    public double getConfidence() {
        return confidence;
    }

    public void setConfidence(double confidence) {
        this.confidence = confidence;
    }

    public String getSuperClass() {
        return superClass;
    }

    public void setSuperClass(String superClass) {
        this.superClass = superClass;
    }

    public List<String> getInterfaces() {
        return interfaces;
    }

    public void setInterfaces(List<String> interfaces) {
        this.interfaces = interfaces;
    }

    public List<FieldInfo> getFields() {
        return fields;
    }

    public void setFields(List<FieldInfo> fields) {
        this.fields = fields;
    }

    public List<MethodInfo> getMethods() {
        return methods;
    }

    public void setMethods(List<MethodInfo> methods) {
        this.methods = methods;
    }

    public String getSourceCodeHash() {
        return sourceCodeHash;
    }

    public void setSourceCodeHash(String sourceCodeHash) {
        this.sourceCodeHash = sourceCodeHash;
    }

    @Override
    public String toString() {
        return String.format("ScannedDomainComponent{type=%s, className='%s', package='%s', detection=%s, confidence=%.2f}",
                type, className, packageName, detectionMethod, confidence);
    }
}

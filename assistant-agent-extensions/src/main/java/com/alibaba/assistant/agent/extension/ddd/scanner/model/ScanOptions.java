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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 项目扫描选项。
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
public class ScanOptions {

    /**
     * 要扫描的包路径模式（如果为空则扫描所有）
     */
    private List<String> includePatterns = new ArrayList<>();
    
    /**
     * 要排除的包路径模式
     */
    private List<String> excludePatterns = new ArrayList<>(Arrays.asList(
            ".*\\.test\\..*",
            ".*\\.tests\\..*",
            ".*Test$",
            ".*Tests$"
    ));
    
    /**
     * 是否扫描注解
     */
    private boolean scanAnnotations = true;
    
    /**
     * 是否扫描命名约定
     */
    private boolean scanNamingConvention = true;
    
    /**
     * 是否扫描包结构
     */
    private boolean scanPackageStructure = true;
    
    /**
     * 是否扫描继承关系
     */
    private boolean scanInheritance = true;
    
    /**
     * 是否读取源代码内容
     */
    private boolean readSourceCode = true;
    
    /**
     * 最大扫描文件数（0表示不限制）
     */
    private int maxFiles = 0;
    
    /**
     * 最小置信度阈值（低于此值的组件不包含在结果中）
     */
    private double minConfidence = 0.5;

    // ============ Builder ============

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private final ScanOptions instance = new ScanOptions();

        public Builder includePatterns(List<String> patterns) {
            instance.includePatterns = patterns != null ? patterns : new ArrayList<>();
            return this;
        }

        public Builder addIncludePattern(String pattern) {
            instance.includePatterns.add(pattern);
            return this;
        }

        public Builder excludePatterns(List<String> patterns) {
            instance.excludePatterns = patterns != null ? patterns : new ArrayList<>();
            return this;
        }

        public Builder addExcludePattern(String pattern) {
            instance.excludePatterns.add(pattern);
            return this;
        }

        public Builder scanAnnotations(boolean scan) {
            instance.scanAnnotations = scan;
            return this;
        }

        public Builder scanNamingConvention(boolean scan) {
            instance.scanNamingConvention = scan;
            return this;
        }

        public Builder scanPackageStructure(boolean scan) {
            instance.scanPackageStructure = scan;
            return this;
        }

        public Builder scanInheritance(boolean scan) {
            instance.scanInheritance = scan;
            return this;
        }

        public Builder readSourceCode(boolean read) {
            instance.readSourceCode = read;
            return this;
        }

        public Builder maxFiles(int max) {
            instance.maxFiles = max;
            return this;
        }

        public Builder minConfidence(double confidence) {
            instance.minConfidence = confidence;
            return this;
        }

        public ScanOptions build() {
            return instance;
        }
    }

    /**
     * 创建默认扫描选项
     */
    public static ScanOptions defaultOptions() {
        return new ScanOptions();
    }

    /**
     * 创建快速扫描选项（只扫描注解和命名约定）
     */
    public static ScanOptions quickScan() {
        return builder()
                .scanAnnotations(true)
                .scanNamingConvention(true)
                .scanPackageStructure(false)
                .scanInheritance(false)
                .readSourceCode(false)
                .build();
    }

    /**
     * 创建完整扫描选项
     */
    public static ScanOptions fullScan() {
        return builder()
                .scanAnnotations(true)
                .scanNamingConvention(true)
                .scanPackageStructure(true)
                .scanInheritance(true)
                .readSourceCode(true)
                .minConfidence(0.3)
                .build();
    }

    // ============ Getters and Setters ============

    public List<String> getIncludePatterns() {
        return includePatterns;
    }

    public void setIncludePatterns(List<String> includePatterns) {
        this.includePatterns = includePatterns;
    }

    public List<String> getExcludePatterns() {
        return excludePatterns;
    }

    public void setExcludePatterns(List<String> excludePatterns) {
        this.excludePatterns = excludePatterns;
    }

    public boolean isScanAnnotations() {
        return scanAnnotations;
    }

    public void setScanAnnotations(boolean scanAnnotations) {
        this.scanAnnotations = scanAnnotations;
    }

    public boolean isScanNamingConvention() {
        return scanNamingConvention;
    }

    public void setScanNamingConvention(boolean scanNamingConvention) {
        this.scanNamingConvention = scanNamingConvention;
    }

    public boolean isScanPackageStructure() {
        return scanPackageStructure;
    }

    public void setScanPackageStructure(boolean scanPackageStructure) {
        this.scanPackageStructure = scanPackageStructure;
    }

    public boolean isScanInheritance() {
        return scanInheritance;
    }

    public void setScanInheritance(boolean scanInheritance) {
        this.scanInheritance = scanInheritance;
    }

    public boolean isReadSourceCode() {
        return readSourceCode;
    }

    public void setReadSourceCode(boolean readSourceCode) {
        this.readSourceCode = readSourceCode;
    }

    public int getMaxFiles() {
        return maxFiles;
    }

    public void setMaxFiles(int maxFiles) {
        this.maxFiles = maxFiles;
    }

    public double getMinConfidence() {
        return minConfidence;
    }

    public void setMinConfidence(double minConfidence) {
        this.minConfidence = minConfidence;
    }
}

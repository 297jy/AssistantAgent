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
package com.alibaba.assistant.agent.extension.ddd.scanner;

import com.alibaba.assistant.agent.extension.ddd.scanner.model.DomainScanResult;
import com.alibaba.assistant.agent.extension.ddd.scanner.model.ScanOptions;

import java.nio.file.Path;

/**
 * 项目领域扫描器接口。
 *
 * <p>扫描指定项目目录，识别DDD领域组件（聚合根、实体、值对象、领域服务、领域事件等）。
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
public interface ProjectDomainScanner {

    /**
     * 扫描指定项目路径，识别DDD领域组件。
     *
     * @param projectPath 项目根路径
     * @param options 扫描选项
     * @return 扫描结果
     */
    DomainScanResult scan(Path projectPath, ScanOptions options);

    /**
     * 使用默认选项扫描项目。
     *
     * @param projectPath 项目根路径
     * @return 扫描结果
     */
    default DomainScanResult scan(Path projectPath) {
        return scan(projectPath, ScanOptions.defaultOptions());
    }

    /**
     * 快速扫描项目（只扫描注解和命名约定）。
     *
     * @param projectPath 项目根路径
     * @return 扫描结果
     */
    default DomainScanResult quickScan(Path projectPath) {
        return scan(projectPath, ScanOptions.quickScan());
    }

    /**
     * 完整扫描项目。
     *
     * @param projectPath 项目根路径
     * @return 扫描结果
     */
    default DomainScanResult fullScan(Path projectPath) {
        return scan(projectPath, ScanOptions.fullScan());
    }
}

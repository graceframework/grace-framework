/*
 * Copyright 2022-2026 the original author or authors.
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
package org.grails.cli.compiler.dependencies;

import java.io.InputStream;
import java.net.URL;

import org.apache.maven.model.Model;
import org.apache.maven.model.building.DefaultModelProcessor;
import org.apache.maven.model.io.DefaultModelReader;
import org.apache.maven.model.locator.DefaultModelLocator;
import org.springframework.boot.SpringBootVersion;

/**
 * DependencyManagement derived from the effective pom of
 * {@code spring-boot-dependencies}.
 *
 * @author Michael Yan
 * @since 2024.2.1
 */
public class SpringBootDependenciesDependencyManagement extends MavenModelDependencyManagement {

    private static final String SPRING_BOOT_DEPENDENCIES_URL = MAVEN_CENTRAL + "org/springframework/boot/spring-boot-dependencies/%s/spring-boot-dependencies-%s.pom";

    public SpringBootDependenciesDependencyManagement() {
        super(readModel());
    }

    private static Model readModel() {
        DefaultModelProcessor modelProcessor = new DefaultModelProcessor();
        modelProcessor.setModelLocator(new DefaultModelLocator());
        modelProcessor.setModelReader(new DefaultModelReader());

        try {
            String springBootVersion = SpringBootVersion.getVersion();
            InputStream is = SpringBootDependenciesDependencyManagement.class.getResourceAsStream(String.format("spring-boot-dependencies-%s.pom", springBootVersion));
            if (is == null) {
                URL url = new URL(String.format(SPRING_BOOT_DEPENDENCIES_URL, springBootVersion, springBootVersion));
                is = url.openStream();
            }
            return modelProcessor.read(is, null);
        }
        catch (Exception ex) {
            throw new IllegalStateException("Failed to build model from spring-boot-dependencies", ex);
        }
    }

}

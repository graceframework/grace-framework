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
package org.grails.boot.devtools;

import java.io.File;

import groovy.lang.Binding;
import groovy.lang.GroovyShell;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.codehaus.groovy.control.CompilationUnit;
import org.codehaus.groovy.control.CompilerConfiguration;
import org.codehaus.groovy.control.Phases;
import org.codehaus.groovy.control.customizers.ImportCustomizer;

import grails.util.BuildSettings;
import grails.util.Environment;

import org.grails.boot.internal.JavaCompiler;
import org.grails.compiler.injection.GrailsAwareClassLoader;
import org.grails.compiler.injection.GrailsAwareInjectionOperation;
import org.grails.io.support.GrailsResourceUtils;

/**
 * Grails source compiler
 *
 * @author Michael Yan
 * @since 2024.0.0
 */
public class GrailsSourceCompiler {

    private static final Log logger = LogFactory.getLog(GrailsSourceCompiler.class);

    public GrailsSourceCompiler() {
    }

    public void compile(File changedFile) {
        String changedPath = changedFile.getPath();
        String basePath = BuildSettings.BASE_DIR.getAbsolutePath();
        if (!changedPath.startsWith(basePath) || (!changedFile.getName().endsWith(".java") && !changedFile.getName().endsWith(".groovy"))) {
            return;
        }

        Environment environment = Environment.getCurrent();
        String location = environment.getReloadLocation();

        CompilerConfiguration compilerConfig = new CompilerConfiguration();
        compilerConfig.setTargetDirectory(new File(location, BuildSettings.BUILD_CLASSES_PATH));

        if (logger.isDebugEnabled()) {
            logger.debug(String.format("Recompiling changed file... [%s]",
                    GrailsResourceUtils.getPathFromBaseDir(changedFile.getAbsolutePath())));
        }
        if (changedFile.getName().endsWith(".java")) {
            if (JavaCompiler.isAvailable()) {
                JavaCompiler.recompile(compilerConfig, changedFile);
            }
            else {
                logger.error(String.format("Cannot recompile [%s], "
                                + "the current JVM is not a JDK (recompilation will not work on a JRE missing the compiler APIs).",
                        changedFile.getName()));
            }
        }
        else {
            compileGroovyFile(compilerConfig, changedFile);
        }
    }

    private void compileGroovyFile(CompilerConfiguration compilerConfig, File changedFile) {
        Binding binding = new Binding();
        binding.setVariable("configuration", compilerConfig);
        CompilerConfiguration configuratorConfig = new CompilerConfiguration();
        ImportCustomizer customizer = new ImportCustomizer();
        customizer.addStaticStars("org.codehaus.groovy.control.customizers.builder.CompilerCustomizationBuilder");
        configuratorConfig.addCompilationCustomizers(customizer);

        GroovyShell shell = new GroovyShell(binding, configuratorConfig);
        File configScript = new File(BuildSettings.TARGET_DIR, "config.groovy");
        if (configScript.exists()) {
            try {
                shell.evaluate(configScript);
            }
            catch (Exception e) {
                logger.error("Could not execute Groovy compiler configuration script: " + configScript.getAbsolutePath(), e);
            }
        }

        GrailsAwareClassLoader classLoader = new GrailsAwareClassLoader(Thread.currentThread().getContextClassLoader(), compilerConfig, true);
        CompilationUnit unit = new CompilationUnit(compilerConfig, null, classLoader);
        unit.addPhaseOperation(new GrailsAwareInjectionOperation(unit), Phases.CANONICALIZATION);
        unit.addSource(changedFile);
        unit.compile();
    }

}

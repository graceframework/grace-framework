/*
 * Copyright 2014-2026 the original author or authors.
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
package org.grails.gradle.plugin.core

import groovy.transform.CompileStatic
import org.apache.tools.ant.taskdefs.condition.Os
import org.gradle.api.Project

/**
 * A extension to the Gradle plugin to configure Grails settings
 *
 * @author Graeme Rocher
 * @author Michael Yan
 * @since 3.0
 */
@CompileStatic
class GrailsExtension {

    Project project

    GrailsExtension(Project project) {
        this.project = project
    }

    /**
     * The path of the app directory,
     * If there is no 'app' in the Gradle project, you can configure it to {@code null}.
     */
    String appPath = 'app'

    /**
     * The default app source directories,
     * eg. 'boot', 'commands', 'controllers', 'domain', 'services', 'taglibs', 'util'.
     *
     * @deprecated since 2024.2.0 in favor of {@links sourceDirs}
     */
    @Deprecated(since = '2024.2.0', forRemoval = true)
    String[] appSourceDirs = ['boot', 'commands', 'controllers', 'domain', 'services', 'taglibs', 'util']

    /**
     * The default app resource directories,
     * eg. 'i18n', 'conf'.
     *
     * @deprecated since 2024.2.0 in favor of {@links resourceDirs}
     */
    @Deprecated(since = '2024.2.0', forRemoval = true)
    String[] appResourceDirs = ['app/i18n', 'app/conf']

    /**
     * The default app source directories,
     * eg. 'app/boot', 'app/commands', 'app/controllers', 'app/domain', 'app/services', 'app/taglibs', 'app/util'.
     *
     * @since 2024.2.0
     */
    String[] sourceDirs = ['app/boot', 'app/commands', 'app/controllers', 'app/domain', 'app/services', 'app/taglibs', 'app/util']

    /**
     * The default app resource directories,
     * eg. 'app/i18n', 'app/conf'.
     *
     * @since 2024.2.0
     */
    String[] resourceDirs = ['app/i18n', 'app/conf']

    /**
     * Whether to invoke native2ascii on resource bundles
     * @deprecated since 2024.0.0 in favor of Gradle's {@link org.gradle.language.jvm.tasks.ProcessResources}
     */
    @Deprecated(since = '2024.0.0', forRemoval = true)
    boolean native2ascii = !Os.isFamily(Os.FAMILY_WINDOWS)

    /**
     * Whether to use Ant to do the conversion
     * @deprecated since 2024.0.0 in favor of Gradle's {@link org.gradle.language.jvm.tasks.ProcessResources}
     */
    @Deprecated(since = '2024.0.0', forRemoval = true)
    boolean native2asciiAnt = false

    /**
     * Whether assets should be packaged in META-INF/assets for plugins
     */
    boolean packageAssets = true

    /**
     * Whether to include subproject dependencies as directories directly on the classpath, instead of as JAR files
     */
    boolean exploded = true

    /**
     * Whether to create a jar file to reference the classpath to prevent classpath too long issues in Windows
     */
    boolean pathingJar = false

    /**
     * Allows defining plugins in the available scopes
     */
    void plugins(Closure pluginDefinitions) {
        def definer = new PluginDefiner(project, exploded)
        project.configure(definer, pluginDefinitions)
    }

}

/*
 * Copyright 2015-2026 the original author or authors.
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

import javax.inject.Inject

import groovy.transform.CompileDynamic
import groovy.transform.CompileStatic
import org.apache.tools.ant.filters.EscapeUnicode
import org.apache.tools.ant.filters.ReplaceTokens
import org.gradle.api.Project
import org.gradle.api.Task
import org.gradle.api.artifacts.Configuration
import org.gradle.api.artifacts.ConfigurationContainer
import org.gradle.api.artifacts.PublishArtifact
import org.gradle.api.file.CopySpec
import org.gradle.api.file.Directory
import org.gradle.api.file.DuplicatesStrategy
import org.gradle.api.file.SourceDirectorySet
import org.gradle.api.internal.tasks.DefaultTaskDependency
import org.gradle.api.plugins.GroovyPlugin
import org.gradle.api.plugins.JavaPlugin
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.tasks.Copy
import org.gradle.api.tasks.GroovySourceDirectorySet
import org.gradle.api.tasks.JavaExec
import org.gradle.api.tasks.SourceSet
import org.gradle.api.tasks.SourceSetContainer
import org.gradle.api.tasks.TaskContainer
import org.gradle.api.tasks.TaskDependency
import org.gradle.api.tasks.TaskProvider
import org.gradle.api.tasks.bundling.Jar
import org.gradle.api.tasks.compile.GroovyCompile
import org.gradle.language.jvm.tasks.ProcessResources
import org.gradle.tooling.provider.model.ToolingModelBuilderRegistry
import org.springframework.boot.gradle.tasks.bundling.BootJar
import org.springframework.boot.gradle.tasks.run.BootRun

import grails.util.Environment
import grails.util.GrailsNameUtils
import org.grails.gradle.plugin.util.SourceSets

/**
 * A Gradle plugin for Grails plugins
 *
 * @author Graeme Rocher
 * @author Michael Yan
 * @since 3.0
 */
@CompileStatic
class GrailsPluginGradlePlugin extends GrailsGradlePlugin {

    public static final String PROCESS_PLUGIN_RESOURCES_TASK_NAME = 'processPluginResources'

    public static final String PLUGIN_GROUP = 'plugin'

    @Inject
    GrailsPluginGradlePlugin(ToolingModelBuilderRegistry registry) {
        super(registry)
    }

    @Override
    void apply(Project project) {
        super.apply(project)

        checkForConfigurationClash(project)

        configureAstSources(project)

        configurePluginResources(project)

        configurePluginJarTask(project)

        configureSourcesJarTask(project)

        configureExplodedDirConfiguration(project)
    }

    @Override
    protected void applySpringBootPlugin(Project project) {
        super.applySpringBootPlugin(project)
        project.tasks.withType(BootJar).configureEach { BootJar bootJar ->
            bootJar.enabled = false
        }
        project.tasks.withType(BootRun).configureEach { BootRun bootRun ->
            bootRun.enabled = false
        }
    }

    protected void checkForConfigurationClash(Project project) {
        project.afterEvaluate {
            String grailsAppPath = SourceSets.resolveGrailsAppPath(project)
            if (grailsAppPath) {
                File yamlConfig = new File(project.projectDir, "${grailsAppPath}/conf/plugin.yml")
                File groovyConfig = new File(project.projectDir, "${grailsAppPath}/conf/plugin.groovy")
                if (yamlConfig.exists() && groovyConfig.exists()) {
                    throw new RuntimeException('A plugin may define a plugin.yml or a plugin.groovy, but not both')
                }
            }
        }
    }

    @Override
    protected void createBuildPropertiesTask(Project project) {
        // no-op
    }

    @CompileDynamic
    protected void configureAstSources(Project project) {
        SourceSetContainer sourceSets = SourceSets.findSourceSets(project)
        project.sourceSets {
            ast {
                groovy {
                    compileClasspath += project.configurations.compileClasspath
                }
            }
            main {
                compileClasspath += sourceSets.ast.output
            }
            test {
                compileClasspath += sourceSets.ast.output
            }
        }

        TaskContainer tasks = project.tasks
        TaskProvider<Copy> copyAstClasses = tasks.register( 'copyAstClasses', Copy) { Copy copy ->
            copy.from sourceSets.ast.output
            copy.into project.layout.buildDirectory.dir('classes/groovy/main')
        }

        tasks.named(JavaPlugin.CLASSES_TASK_NAME).configure { it.dependsOn(copyAstClasses) }

        tasks.withType(JavaExec).configureEach {
            it.classpath += sourceSets.ast.output
        }

        Task javadocTask = tasks.findByName(JavaPlugin.JAVADOC_TASK_NAME)
        Task groovydocTask = tasks.findByName(GroovyPlugin.GROOVYDOC_TASK_NAME)
        if (javadocTask) {
            javadocTask.configure {
                source += sourceSets.ast.allJava
            }
        }

        if (groovydocTask) {
            if (tasks.findByName('javadocJar') == null) {
                tasks.register('javadocJar', Jar).configure {
                    it.archiveClassifier.set(JavaPlugin.JAVADOC_TASK_NAME)
                    it.from groovydocTask.outputs
                    it.dependsOn(javadocTask)
                }
            }

            groovydocTask.configure {
                source += sourceSets.ast.allJava
            }
        }
    }

    protected void configurePluginResources(Project project) {
        Map<String, String> replaceTokens = [
                'info.app.name': GrailsNameUtils.getScriptName(getGrailsProjectName(project)),
                'info.app.version': project.version?.toString(),
                'info.app.grailsVersion': grailsVersion
        ]
        SourceSetContainer sourceSets = project.extensions.getByType(JavaPluginExtension).sourceSets
        SourceSet mainSourceSet = sourceSets.getByName(SourceSet.MAIN_SOURCE_SET_NAME)
        File resourcesDir = mainSourceSet.getOutput().getResourcesDir()
        Directory commandsDir = project.layout.projectDirectory.dir('src/main/scripts')
        Directory templatesDir = project.layout.projectDirectory.dir('src/main/templates')
        Directory viewsDir = project.layout.projectDirectory.dir('app/views')

        TaskProvider<ProcessPluginResourcesTask> processPluginResources = project.tasks.register(PROCESS_PLUGIN_RESOURCES_TASK_NAME,
                ProcessPluginResourcesTask) { ProcessPluginResourcesTask task ->
            task.setGroup(PLUGIN_GROUP)
            task.setDescription('Processes the Grace Plugin resources.')
            task.commandsDir.set(commandsDir)
            task.templatesDir.set(templatesDir)
            task.destinationDir.set(resourcesDir)
        }

        project.tasks.named(mainSourceSet.getProcessResourcesTaskName(), Copy).configure { Copy copy ->
            copy.dependsOn(processPluginResources)
            copy.setDuplicatesStrategy(DuplicatesStrategy.INCLUDE)
            copy.exclude('spring/resources.groovy')
            copy.from(mainSourceSet.resources) { CopySpec spec ->
                spec.filter(ReplaceTokens, tokens: replaceTokens)
                spec.include('**/*.groovy')
                spec.include('**/*.yml')
                spec.include('**/*.xml')
            }
            copy.from(mainSourceSet.resources) { CopySpec spec ->
                spec.include('**/messages*.properties')
                spec.filter(ReplaceTokens, tokens: replaceTokens)
                spec.filter(EscapeUnicode)
            }
            copy.from(viewsDir) { CopySpec spec ->
                spec.includeEmptyDirs = false
                spec.into('views')
                spec.exclude('**/*.gsp')
                spec.exclude('**/*.gson')
                spec.exclude('**/*.gml')
            }
        }
    }

    protected void configurePluginJarTask(Project project) {
        project.tasks.named(JavaPlugin.JAR_TASK_NAME, Jar).configure { Jar jarTask ->
            jarTask.enabled = true
            jarTask.archiveClassifier.set('plugin')
            jarTask.includeEmptyDirs = false
            jarTask.exclude('application.yml', 'application.groovy', 'logback.groovy', 'logback.xml', 'logback-spring.xml')
        }
    }

    @CompileStatic
    protected void configureSourcesJarTask(Project project) {
        TaskContainer taskContainer = project.tasks
        if (taskContainer.findByName('sourcesJar') == null) {
            taskContainer.register('sourcesJar', Jar).configure { Jar jarTask ->
                jarTask.archiveClassifier.set('sources')
                jarTask.from SourceSets.findMainSourceSet(project).allSource
            }
        }
    }

    /**
     * Configures an exploded configuration that can be used to build the classpath of the application
     * from subprojects that are plugins without constructing a JAR file
     *
     * @param project The project instance
     */
    protected void configureExplodedDirConfiguration(Project project) {
        ConfigurationContainer configurations = project.configurations

        Configuration runtimeConfiguration = configurations.findByName(JavaPlugin.RUNTIME_CLASSPATH_CONFIGURATION_NAME)
        Configuration explodedConfiguration = configurations.create('exploded')
        explodedConfiguration.extendsFrom(runtimeConfiguration)

        if (Environment.isDevelopmentRun() && isExploded(project)) {
            runtimeConfiguration.artifacts.clear()
            // add the subproject classes as outputs

            GroovyCompile groovyCompile = (GroovyCompile) project.tasks.findByName('compileGroovy')
            ProcessResources processResources = (ProcessResources) project.tasks.findByName(JavaPlugin.PROCESS_RESOURCES_TASK_NAME)

            runtimeConfiguration.artifacts.add(new ExplodedDir(groovyCompile.destinationDirectory.get().asFile, groovyCompile, processResources))
            explodedConfiguration.artifacts.add(new ExplodedDir(processResources.destinationDir, groovyCompile, processResources))
        }
    }

    @Override
    protected GrailsProjectType getGrailsProjectType() {
        GrailsProjectType.PLUGIN
    }

    @Override
    protected String getGrailsProjectName(Project project) {
        SourceSet sourceSet = project.getExtensions().getByType(JavaPluginExtension).getSourceSets().getByName(SourceSet.MAIN_SOURCE_SET_NAME)
        SourceDirectorySet groovySourceSet = sourceSet.getExtensions().getByType(GroovySourceDirectorySet)
        File grailsPluginFile = groovySourceSet.getFiles().find { File f -> f.name.endsWith('GrailsPlugin.groovy') }
        if (grailsPluginFile != null) {
            return grailsPluginFile.name.substring(0, grailsPluginFile.name.indexOf('GrailsPlugin.groovy'))
        }
        return project.name
    }

    @CompileDynamic
    private boolean isExploded(Project project) {
        Boolean.valueOf(project.properties.getOrDefault('exploded', 'false').toString())
    }

    static class ExplodedDir implements PublishArtifact {

        final String extension = ''
        final String type = 'dir'
        final Date date = new Date()

        final File file
        final TaskDependency buildDependencies

        ExplodedDir(File file, Object... tasks) {
            this.file = file
            this.buildDependencies = new DefaultTaskDependency().add(tasks)
        }

        @Override
        String getName() {
            file.name
        }

        @Override
        String getClassifier() {
            ''
        }

    }

}

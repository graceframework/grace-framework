/*
 * Copyright 2017-2026 the original author or authors.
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
package org.grails.cli.core.io

import org.eclipse.aether.artifact.Artifact
import org.eclipse.aether.graph.Dependency

class GradleDependency implements Comparable<GradleDependency> {

    static final Map<String, String> SCOPE_MAP = [
            console: 'console',
            compile: 'implementation',
            compileOnly: 'compileOnly',
            runtime: 'runtimeOnly',
            testRuntime: 'testRuntimeOnly',
            testCompile: 'testImplementation',
            provided: 'developmentOnly',
            profile: 'profile'
    ]

    private final String scope
    private final String dependency

    GradleDependency(String scope, String dependency) {
        this.scope = scope
        this.dependency = dependency
    }

    GradleDependency(Dependency dependency) {
        this(dependency, true)
    }

    GradleDependency(Dependency dependency, boolean compatible) {
        this(compatible ? SCOPE_MAP.get(dependency.scope) : dependency.scope, dependency)
    }

    GradleDependency(String scope, Dependency dependency) {
        this.scope = scope
        Artifact artifact = dependency.artifact
        String v = artifact.version.replace('BOM', '')
        String groupArtifactVersion = artifact.groupId + ':' + artifact.artifactId + (v ? ':' + v : '')

        String variantCall = null
        String variant = artifact.properties?.'variant'
        if (variant) {
            variantCall = "${variant}(\"${groupArtifactVersion}\")"
        }
        StringBuilder artifactString = new StringBuilder()
        if (dependency.exclusions != null && !dependency.exclusions.empty) {
            artifactString.append('(')
        }
        else {
            artifactString.append(' ')
        }
        artifactString.append(variantCall ?: '"' + groupArtifactVersion + '"')

        String ln = System.getProperty('line.separator')

        if (dependency.exclusions != null && !dependency.exclusions.empty) {
            artifactString.append(') {').append(ln)
            for (e in dependency.exclusions) {
                artifactString.append('    ')
                              .append('exclude')

                artifactString.append(' group: "').append(e.groupId).append('",')
                artifactString.append(' module: "').append(e.artifactId).append('"')

                artifactString.append(ln)
            }
            artifactString.append('}')
        }
        this.dependency = artifactString.toString()
    }

    String toString(int spaces) {
        (scope + dependency).replaceAll('(?m)^', ' ' * spaces)
    }

    String getScope() {
        scope
    }

    String getDependency() {
        dependency
    }

    @Override
    int compareTo(GradleDependency d) {
        int s = this.scope <=> d.scope
        if (s) {
            return s
        }
        else {
            int ind = dependency.indexOf(':')
            String group = dependency.substring(0, ind)
            String artifact = dependency.substring(ind + 1, dependency.length())

            String otherDependency = d.dependency
            int otherInd = otherDependency.indexOf(':')
            String otherGroup = otherDependency.substring(0, otherInd)
            String otherArtifact = otherDependency.substring(otherInd + 1, otherDependency.length())

            int g = group <=> otherGroup
            int a = artifact <=> otherArtifact
            return g ? g : a
        }
    }

}

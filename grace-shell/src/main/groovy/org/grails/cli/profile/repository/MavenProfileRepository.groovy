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
package org.grails.cli.profile.repository

import groovy.transform.CompileDynamic
import groovy.transform.CompileStatic
import groovy.xml.XmlSlurper
import org.eclipse.aether.artifact.Artifact
import org.eclipse.aether.artifact.DefaultArtifact
import org.eclipse.aether.graph.Dependency

import grails.util.GrailsVersion
import org.grails.cli.compiler.dependencies.GrailsDependenciesDependencyManagement
import org.grails.cli.compiler.grape.DependencyResolutionContext
import org.grails.cli.compiler.grape.DependencyResolutionFailedException
import org.grails.cli.compiler.grape.MavenResolverGrapeEngine
import org.grails.cli.profile.Profile

/**
 *  Resolves profiles from a configured list of repositories using Aether
 *
 * @author Graeme Rocher
 * @author Michael Yan
 * @since 3.1
 */
@CompileStatic
class MavenProfileRepository extends AbstractJarProfileRepository {

    public static final GrailsRepositoryConfiguration DEFAULT_REPO = new GrailsRepositoryConfiguration(
            'mavenCentral', new URI(GrailsDependenciesDependencyManagement.MAVEN_CENTRAL), false)

    public static final GrailsRepositoryConfiguration SONATYPE_SNAPSHOT_REPO = new GrailsRepositoryConfiguration(
            'SonatypeSnapshot', new URI(GrailsDependenciesDependencyManagement.SONATYPE_REPO_SNAPSHOT), true)

    public static final GrailsRepositoryConfiguration GRAILS_CORE_REPO = new GrailsRepositoryConfiguration(
            'grailsCore', new URI(GrailsDependenciesDependencyManagement.GRAILS_CORE_REPO), false)

    public static final GrailsRepositoryConfiguration GRADLE_RELEASES_REPO = new GrailsRepositoryConfiguration(
            'gradleReleases', new URI(GrailsDependenciesDependencyManagement.GRADLE_RELEASES_REPO), false)

    public static final GrailsRepositoryConfiguration MAVEN_LOCAL_REPO = getMavenLocalRepoConfiguration()

    List<GrailsRepositoryConfiguration> repositoryConfigurations
    MavenResolverGrapeEngine grapeEngine
    GroovyClassLoader classLoader
    DependencyResolutionContext resolutionContext
    GrailsDependenciesDependencyManagement profileDependencyVersions
    private GrailsVersion grailsVersion = GrailsVersion.current()
    private boolean resolved = false

    MavenProfileRepository() {
        this([MAVEN_LOCAL_REPO, SONATYPE_SNAPSHOT_REPO, DEFAULT_REPO])
    }

    MavenProfileRepository(String grailsVersion) {
        this(getGrailsRepositoryConfigurations(grailsVersion), grailsVersion)
    }

    MavenProfileRepository(List<GrailsRepositoryConfiguration> repositoryConfigurations) {
        this(repositoryConfigurations, null)
    }

    MavenProfileRepository(List<GrailsRepositoryConfiguration> repositoryConfigurations, String grailsVersion) {
        this.repositoryConfigurations = repositoryConfigurations
        this.classLoader = new GroovyClassLoader(Thread.currentThread().contextClassLoader)
        this.resolutionContext = new DependencyResolutionContext()
        this.grapeEngine = GrailsMavenGrapeEngineFactory.create(classLoader, repositoryConfigurations, resolutionContext)
        this.profileDependencyVersions = new GrailsDependenciesDependencyManagement(grailsVersion)
        this.resolutionContext.addDependencyManagement(profileDependencyVersions)
        this.grailsVersion = grailsVersion != null ? GrailsVersion.version(grailsVersion) : GrailsVersion.current()
    }

    @Override
    Profile getProfile(String profileName, Boolean parentProfile) {
        String profileShortName = profileName
        String profileVersion = ''
        if (profileName.contains(':')) {
            String coords
            int size = profileName.split(':').size()
            if (size > 2) {
                coords = profileName
            }
            else {
                coords = getDefaultGroupId() + ':' + profileName
            }
            def art = new DefaultArtifact(coords)
            profileShortName = art.artifactId
            profileVersion = art.version
        }

        Profile profile = super.getProfile(profileShortName)
        if (profile == null || profile.name != profileShortName || profile.version != profileVersion) {
            return resolveProfile(profileName)
        }
        profile
    }

    @Override
    String getDefaultGroupId() {
        this.grailsVersion.majorVersion >= 2020 ?
                DEFAULT_PROFILE_GROUPID : (this.grailsVersion.majorVersion >= 7 ?
                APACHE_GRAILS_PROFILE_GROUPID : GRAILS_PROFILE_GROUPID)
    }

    @Override
    Profile getProfile(String profileName) {
        getProfile(profileName, false)
    }

    protected Profile resolveProfile(String profileName) {
        Artifact art = getProfileArtifact(profileName)
        String artVersion = art.version ?:
                ((this.grailsVersion.majorVersion >= 7 && this.grailsVersion.majorVersion < 2020) ? this.grailsVersion.version : null)

        try {
            this.grapeEngine.grab(group: art.groupId, module: art.artifactId, version: artVersion)
        }
        catch (DependencyResolutionFailedException fe) {
            fe.printStackTrace()
        }

        processUrls()
        super.getProfile(art.artifactId)
    }

    protected void processUrls() {
        def urls = this.classLoader.getURLs()
        for (URL url in urls) {
            registerProfile(url, new URLClassLoader([url] as URL[], Thread.currentThread().contextClassLoader))
        }
    }

    @Override
    List<Profile> getAllProfiles() {
        if (!this.resolved) {
            List<Map> profiles = []
            this.resolutionContext.managedDependencies.each { Dependency dep ->
                if (dep.artifact.groupId == defaultGroupId) {
                    profiles.add([group: dep.artifact.groupId, module: dep.artifact.artifactId, version: dep.artifact.version])
                }
            }
            profiles.sort { it.module }

            for (Map profile in profiles) {
                this.grapeEngine.grab(profile)
            }

            File localData = new File(System.getProperty('user.home'), '/.m2/repository/org/graceframework/profiles')
            if (GrailsVersion.current().isSnapshot() && localData.exists()) {
                localData.eachDir { File dir ->
                    if (!dir.name.startsWith('.')) {
                        File profileData = new File(dir, '/maven-metadata-local.xml')
                        if (profileData.exists()) {
                            String currentVersion = parseCurrentVersion(profileData)
                            File profileFile = new File(dir, "$currentVersion/${dir.name}-${currentVersion}.jar")
                            if (profileFile.exists()) {
                                this.classLoader.addURL(profileFile.toURI().toURL())
                            }
                        }
                    }
                }
            }

            processUrls()
            this.resolved = true
        }
        super.getAllProfiles()
    }

    @CompileDynamic
    protected static String parseCurrentVersion(File localData) {
        new XmlSlurper().parse(localData).versioning.versions.version[0].text()
    }

    private static List<GrailsRepositoryConfiguration> getGrailsRepositoryConfigurations(String graceVersion) {
        if (GrailsVersion.version(graceVersion).snapshot) {
            return [MAVEN_LOCAL_REPO, SONATYPE_SNAPSHOT_REPO, DEFAULT_REPO, GRAILS_CORE_REPO, GRADLE_RELEASES_REPO]
        }
        else {
            return [DEFAULT_REPO, GRAILS_CORE_REPO, GRADLE_RELEASES_REPO]
        }
    }

    private static GrailsRepositoryConfiguration getMavenLocalRepoConfiguration() {
        String mavenRoot = System.getProperty('maven.home')
        File defaultM2HomeDirectory = mavenRoot ? new File(mavenRoot)
                : new File(System.getProperty('user.home'), '.m2')

        File m2RepoDirectory = new File(defaultM2HomeDirectory, 'repository')
        new GrailsRepositoryConfiguration('mavenLocal', m2RepoDirectory.toURI(), true)
    }

}

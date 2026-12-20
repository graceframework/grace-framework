/*
 * Copyright 2004-2026 the original author or authors.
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
package org.grails.plugins.domain

import org.springframework.core.PriorityOrdered

import grails.plugins.Plugin
import grails.util.GrailsUtil

/**
 * Configures the domain classes in the spring context.
 *
 * @author Graeme Rocher
 * @author Michael Yan
 * @since 0.4
 */
class DomainClassGrailsPlugin extends Plugin implements PriorityOrdered {

    def watchedResources = ['file:./grails-app/domain/**/*.groovy',
                            'file:./plugins/*/grails-app/domain/**/*.groovy',
                            'file:./app/domain/**/*.groovy',
                            'file:./plugins/*/app/domain/**/*.groovy']

    def version = GrailsUtil.getGrailsVersion()
    def grailsVersion = '2024.0.0 > *'
    def loadAfter = ['controllers', 'dataSource']

    Closure doWithSpring() {
        { ->

        }
    }

    @Override
    int getOrder() {
        300
    }

}

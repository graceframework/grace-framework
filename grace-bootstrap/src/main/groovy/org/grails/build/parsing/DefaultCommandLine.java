/*
 * Copyright 2011-2026 the original author or authors.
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
package org.grails.build.parsing;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import grails.util.Environment;

/**
 * Implementation of the {@link CommandLine} interface.
 *
 * @author Graeme Rocher
 * @author Michael Yan
 * @since 2.0
 */
public class DefaultCommandLine implements CommandLine {

    Properties systemProperties = new Properties();

    LinkedHashMap<String, Object> undeclaredOptions = new LinkedHashMap<>();

    LinkedHashMap<String, SpecifiedOption> declaredOptions = new LinkedHashMap<>();

    List<String> remainingArgs = new ArrayList<>();

    private String environment;

    private String commandName;

    private String[] rawArguments;

    public void addDeclaredOption(String name, Option option) {
        addDeclaredOption(name, option, Boolean.TRUE);
    }

    public void addUndeclaredOption(String option) {
        this.undeclaredOptions.put(option, Boolean.TRUE);
    }

    public void addUndeclaredOption(String option, Object value) {
        this.undeclaredOptions.put(option, value);
    }

    public void addDeclaredOption(String name, Option option, Object value) {
        SpecifiedOption so = new SpecifiedOption();
        so.option = option;
        so.value = value;

        this.declaredOptions.put(name, so);
    }

    @Override
    public CommandLine parseNew(String[] args) {
        DefaultCommandLine defaultCommandLine = new DefaultCommandLine();
        defaultCommandLine.systemProperties.putAll(this.systemProperties);
        defaultCommandLine.undeclaredOptions.putAll(this.undeclaredOptions);
        defaultCommandLine.declaredOptions.putAll(this.declaredOptions);
        CommandLineParser parser = new CommandLineParser();
        return parser.parse(defaultCommandLine, args);
    }

    public void setEnvironment(String environment) {
        this.environment = environment;
        System.setProperty(Environment.KEY, environment);
    }

    @Override
    public void setCommand(String name) {
        this.commandName = name;
    }

    @Override
    public String getEnvironment() {
        String env = lookupEnvironmentForCommand();

        System.setProperty(Environment.KEY, env);
        System.setProperty(Environment.DEFAULT, String.valueOf(this.environment == null));

        return env;
    }

    @Override
    public String lookupEnvironmentForCommand() {
        if (hasOption(CommandLine.ENV_ARGUMENT)) {
            String env = String.valueOf(optionValue(CommandLine.ENV_ARGUMENT));
            setEnvironment(env);
            return env;
        }
        if (System.getProperty(Environment.KEY) != null) {
            String env = System.getProperty(Environment.KEY);
            setEnvironment(env);
            return System.getProperty(Environment.KEY);
        }

        return Environment.DEVELOPMENT.getName();
    }

    @Override
    public boolean isEnvironmentSet() {
        return this.environment != null || hasOption(CommandLine.ENV_ARGUMENT) || System.getProperty(Environment.KEY) != null;
    }

    public void setCommandName(String cmd) {
        if (REFRESH_DEPENDENCIES_ARGUMENT.equals(cmd)) {
            addUndeclaredOption(REFRESH_DEPENDENCIES_ARGUMENT);
        }
        this.commandName = cmd;
    }

    @Override
    public String getCommandName() {
        return this.commandName;
    }

    public void addRemainingArg(String arg) {
        this.remainingArgs.add(arg);
    }

    @Override
    public List<String> getRemainingArgs() {
        return this.remainingArgs;
    }

    @Override
    public String[] getRemainingArgsArray() {
        return this.remainingArgs.toArray(new String[0]);
    }

    @Override
    public Properties getSystemProperties() {
        return this.systemProperties;
    }

    @Override
    public boolean hasOption(String name) {
        return this.declaredOptions.containsKey(name) || this.undeclaredOptions.containsKey(name);
    }

    @Override
    public Object optionValue(String name) {
        if (this.declaredOptions.containsKey(name)) {
            SpecifiedOption specifiedOption = this.declaredOptions.get(name);
            return specifiedOption.value;
        }
        if (this.undeclaredOptions.containsKey(name)) {
            return this.undeclaredOptions.get(name);
        }
        return null;
    }

    @Override
    public Map.Entry<String, Object> lastOption() {
        Iterator<Map.Entry<String, Object>> i = this.undeclaredOptions.entrySet().iterator();
        while (i.hasNext()) {
            Map.Entry<String, Object> next = i.next();
            if (!i.hasNext()) {
                return next;
            }
        }
        return null;
    }

    @Override
    public String getRemainingArgsString() {
        return remainingArgsToString(" ", false);
    }

    @Override
    public String getRemainingArgsWithOptionsString() {
        return remainingArgsToString(" ", true);
    }

    @Override
    public String getRemainingArgsLineSeparated() {
        return remainingArgsToString("\n", false);
    }

    private String remainingArgsToString(String separator, boolean includeOptions) {
        StringBuilder sb = new StringBuilder();
        String sep = "";
        List<String> args = new ArrayList<>(this.remainingArgs);
        if (includeOptions) {
            for (Map.Entry<String, Object> entry : this.undeclaredOptions.entrySet()) {
                if (entry.getValue() instanceof Boolean && ((Boolean) entry.getValue())) {
                    args.add('-' + entry.getKey());
                }
                else {
                    args.add('-' + entry.getKey() + '=' + entry.getValue());
                }
            }
        }
        for (String arg : args) {
            sb.append(sep).append(arg);
            sep = separator;
        }
        return sb.toString();
    }

    @Override
    public Map<String, Object> getDeclaredOptions() {
        Map<String, Object> declaredOptions = new LinkedHashMap<>();

        for (Map.Entry<String, SpecifiedOption> entry : this.declaredOptions.entrySet()) {
            declaredOptions.put(entry.getKey(), entry.getValue().getValue());
        }
        return declaredOptions;
    }

    @Override
    public Map<String, Object> getUndeclaredOptions() {
        return this.undeclaredOptions;
    }

    public void addSystemProperty(String name, String value) {
        if (Environment.KEY.equals(name)) {
            setEnvironment(value);
        }
        this.systemProperties.put(name, value);
    }

    public void setRawArguments(String[] args) {
        this.rawArguments = args;
    }

    @Override
    public String[] getRawArguments() {
        return this.rawArguments;
    }

    public static class SpecifiedOption {

        private Option option;

        private Object value;

        public Option getOption() {
            return this.option;
        }

        public Object getValue() {
            return this.value;
        }

    }

}

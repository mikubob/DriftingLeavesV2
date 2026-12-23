package com.xuan.security.model;

import java.util.List;
import java.util.Map;

public record Grants(String version, boolean enabled, List<String> roles, Map<String, DataScope> permissions) {}

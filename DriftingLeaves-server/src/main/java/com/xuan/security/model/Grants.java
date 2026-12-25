package com.xuan.security.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.util.List;
import java.util.Map;

@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
public class Grants {

    private String version;
    private boolean enabled;
    private List<String> roles;
    private Map<String, DataScope> permissions;
}

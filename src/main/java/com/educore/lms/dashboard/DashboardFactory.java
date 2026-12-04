package com.educore.lms.dashboard;

import com.educore.lms.common.exception.ResourceNotFoundException;
import com.educore.lms.user.RoleName;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Design Pattern: Factory - Resolves the role-specific {@link DashboardBuilder} from an {@link EnumMap} keyed by {@link RoleName}.
 */
@Component
public class DashboardFactory {

    private final Map<RoleName, DashboardBuilder> builders;

    public DashboardFactory(List<DashboardBuilder> builderList) {
        EnumMap<RoleName, DashboardBuilder> map = new EnumMap<>(RoleName.class);
        if (builderList != null) {
            for (DashboardBuilder builder : builderList) {
                map.put(builder.supports(), builder);
            }
        }
        this.builders = map;
    }

    public DashboardBuilder getBuilder(RoleName role) {
        if (role == null) {
            throw new ResourceNotFoundException("No dashboard builder registered for role: null");
        }
        DashboardBuilder builder = builders.get(role);
        if (builder == null) {
            throw new ResourceNotFoundException("No dashboard builder registered for role: " + role);
        }
        return builder;
    }
}

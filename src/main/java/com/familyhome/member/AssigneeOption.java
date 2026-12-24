package com.familyhome.member;

public record AssigneeOption(
        Long id, String username, boolean driver, boolean taskManager, Role role) {

    public static AssigneeOption from(AppUser user) {
        return new AssigneeOption(
                user.getId(),
                user.getUsername(),
                user.isDriver(),
                user.isTaskManager(),
                user.getRole());
    }
}

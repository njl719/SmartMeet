package com.smartmeet.service;

import com.smartmeet.model.AbstractUser;

/**
 * Holds the currently authenticated user for the desktop session.
 */
public final class SessionContext {
    private static final SessionContext INSTANCE = new SessionContext();
    private volatile AbstractUser currentUser;

    private SessionContext() {
    }

    public static SessionContext getInstance() {
        return INSTANCE;
    }

    public void setCurrentUser(AbstractUser user) {
        this.currentUser = user;
    }

    public AbstractUser getCurrentUser() {
        return currentUser;
    }

    public boolean isLoggedIn() {
        return currentUser != null;
    }

    public void clear() {
        this.currentUser = null;
    }
}

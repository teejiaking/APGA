package com.beginsecure.ap_ga.model;

/**
 * Singleton holding the currently logged-in user for the duration of the session.
 */
public class Session {

    private static Session instance;
    private User currentUser;

    private Session() {}

    public static Session getInstance() {
        if (instance == null) instance = new Session();
        return instance;
    }

    public User getCurrentUser()          { return currentUser; }
    public void setCurrentUser(User user) { currentUser = user; }

    public boolean isLoggedIn()  { return currentUser != null; }

    public void logout() { currentUser = null; }
}

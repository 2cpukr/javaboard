package com.javaboard.service.system;

import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;

/** Tells the errors that come of the database being out of reach from the ones that come of what was asked of it. */
public final class DatabaseErrors {

    private DatabaseErrors() {
    }

    /** Whether the database gave no connection, or it broke (SQLSTATE class 08): writing about it now would fail too. */
    public static boolean noConnection(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause() == cause ? null : cause.getCause()) {
            if (cause instanceof SQLTransientConnectionException
                    || cause instanceof SQLException sql && String.valueOf(sql.getSQLState()).startsWith("08")) {
                return true;
            }
        }
        return false;
    }
}

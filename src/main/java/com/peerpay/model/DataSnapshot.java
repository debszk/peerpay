package com.peerpay.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

public class DataSnapshot implements Serializable {
    private static final long serialVersionUID = 1L;

    public List<User> users = new ArrayList<>();
    public List<Obligation> obligations = new ArrayList<>();
    public List<Notification> notifications = new ArrayList<>();
}

package com.peerpay.model;

import com.peerpay.exception.ValidationException;

public interface Validatable {
    void validate() throws ValidationException;
}

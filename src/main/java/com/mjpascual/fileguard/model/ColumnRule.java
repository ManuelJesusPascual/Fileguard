package com.mjpascual.fileguard.model;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class ColumnRule {
    private boolean required;
    private String type; // string, number, integer, email
    private BigDecimal min;
    private BigDecimal max;
}

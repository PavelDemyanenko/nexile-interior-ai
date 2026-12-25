package com.designgen.application.tools;

import java.util.List;

public record ProductImportResult(int created, int updated, List<String> errors) {

    public int total() {
        return created + updated;
    }
}

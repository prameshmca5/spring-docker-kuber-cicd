package com.example.commonservice.api;

import com.example.commonservice.domain.Country;

/**
 * Body of POST /api/common/countries: only name and code. The id is generated
 * by the database, so binding the JSON straight onto the Country entity would
 * have let a caller overwrite an existing row.
 */
public record CreateCountryRequest(String name, String code) {

    public Country toEntity() {
        Country c = new Country();
        c.setName(name);
        c.setCode(code);
        return c;
    }
}

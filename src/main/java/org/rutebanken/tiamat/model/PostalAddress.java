package org.rutebanken.tiamat.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;

@Entity
public class PostalAddress extends EntityInVersionStructure {

    private String street;

    private String town;

    @Column(name = "postal_region")
    private String postalRegion;

    @Column(name = "post_code")
    private String postCode;

    @Column(name = "address_line2")
    private String addressLine2;

    @Column(name = "house_number")
    private String houseNumber;

    @Column(name = "building_name")
    private String buildingName;

    private String suburb;

    @Column(name = "post_code_extension")
    private String postCodeExtension;

    @Column(name = "country_ref")
    private String countryRef;

    @Column(name = "country_name")
    private String countryName;


    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getStreet() {
        return street;
    }

    public void setStreet(String street) {
        this.street = street;
    }

    public String getTown() {
        return town;
    }

    public void setTown(String town) {
        this.town = town;
    }

    public String getPostalRegion() {
        return postalRegion;
    }

    public void setPostalRegion(String postalRegion) {
        this.postalRegion = postalRegion;
    }

    public String getPostCode() {
        return postCode;
    }

    public void setPostCode(String postCode) {
        this.postCode = postCode;
    }


    public String getAddressLine2() {
        return addressLine2;
    }

    public void setAddressLine2(String addressLine2) {
        this.addressLine2 = addressLine2;
    }

    public String getHouseNumber() {
        return houseNumber;
    }

    public void setHouseNumber(String houseNumber) {
        this.houseNumber = houseNumber;
    }

    public String getBuildingName() {
        return buildingName;
    }

    public void setBuildingName(String buildingName) {
        this.buildingName = buildingName;
    }

    public String getSuburb() {
        return suburb;
    }

    public void setSuburb(String suburb) {
        this.suburb = suburb;
    }

    public String getPostCodeExtension() {
        return postCodeExtension;
    }

    public void setPostCodeExtension(String postCodeExtension) {
        this.postCodeExtension = postCodeExtension;
    }

    public String getCountryRef() {
        return countryRef;
    }

    public void setCountryRef(String countryRef) {
        this.countryRef = countryRef;
    }

    public String getCountryName() {
        return countryName;
    }

    public void setCountryName(String countryName) {
        this.countryName = countryName;
    }
}

/*
 * Licensed under the EUPL, Version 1.2 or – as soon they will be approved by
 * the European Commission - subsequent versions of the EUPL (the "Licence");
 * You may not use this work except in compliance with the Licence.
 * You may obtain a copy of the Licence at:
 *
 *   https://joinup.ec.europa.eu/software/page/eupl
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the Licence is distributed on an "AS IS" basis,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the Licence for the specific language governing permissions and
 * limitations under the Licence.
 */

package org.rutebanken.tiamat.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.util.Objects;

@Embeddable
public class ParkingResponsibilityRole {

    @Column(name = "responsibility_set_role")
    private Boolean responsibilitySetRole;

    @Column(name = "stakeholder_role_types")
    private String stakeholderRoleTypes;

    @Column(name = "data_role_types")
    private String dataRoleTypes;

    @Column(name = "type_of_responsibility_role_ref")
    private String typeOfResponsibilityRoleRef;

    @Column(name = "role_description", length = 4000)
    private String roleDescription;

    @Column(name = "type_of_responsibility_role_external")
    private Boolean typeOfResponsibilityRoleExternal;

    @Column(name = "type_of_responsibility_role_name")
    private String typeOfResponsibilityRoleName;

    @Column(name = "type_of_responsibility_role_short_name")
    private String typeOfResponsibilityRoleShortName;

    @Column(name = "type_of_responsibility_role_description", length = 4000)
    private String typeOfResponsibilityRoleDescription;

    @Column(name = "type_of_responsibility_role_private_code")
    private String typeOfResponsibilityRolePrivateCode;

    @Column(name = "operator_ref")
    private Boolean operatorRef;

    @Column(name = "organisation_imported_id")
    private String organisationImportedId;

    @Column(name = "organisation_external")
    private Boolean organisationExternal;

    @Column(name = "organisation_netex_class")
    private String organisationNetexClass;

    @Column(name = "company_number")
    private String companyNumber;

    @Column(name = "organisation_name")
    private String organisationName;

    @Column(name = "organisation_short_name")
    private String organisationShortName;

    @Column(name = "organisation_legal_name")
    private String organisationLegalName;

    @Column(name = "organisation_types")
    private String organisationTypes;

    @Column(name = "contact_person")
    private String contactPerson;

    @Column(name = "email")
    private String email;

    @Column(name = "phone")
    private String phone;

    @Column(name = "fax")
    private String fax;

    @Column(name = "url", length = 1000)
    private String url;

    @Column(name = "further_details", length = 4000)
    private String furtherDetails;

    public Boolean getResponsibilitySetRole() {
        return responsibilitySetRole;
    }

    public void setResponsibilitySetRole(Boolean responsibilitySetRole) {
        this.responsibilitySetRole = responsibilitySetRole;
    }

    public String getStakeholderRoleTypes() {
        return stakeholderRoleTypes;
    }

    public void setStakeholderRoleTypes(String stakeholderRoleTypes) {
        this.stakeholderRoleTypes = stakeholderRoleTypes;
    }

    public String getDataRoleTypes() {
        return dataRoleTypes;
    }

    public void setDataRoleTypes(String dataRoleTypes) {
        this.dataRoleTypes = dataRoleTypes;
    }

    public String getTypeOfResponsibilityRoleRef() {
        return typeOfResponsibilityRoleRef;
    }

    public void setTypeOfResponsibilityRoleRef(String typeOfResponsibilityRoleRef) {
        this.typeOfResponsibilityRoleRef = typeOfResponsibilityRoleRef;
    }

    public String getRoleDescription() {
        return roleDescription;
    }

    public void setRoleDescription(String roleDescription) {
        this.roleDescription = roleDescription;
    }

    public Boolean getOperatorRef() {
        return operatorRef;
    }

    public void setOperatorRef(Boolean operatorRef) {
        this.operatorRef = operatorRef;
    }

    public String getOrganisationImportedId() {
        return organisationImportedId;
    }

    public void setOrganisationImportedId(String organisationImportedId) {
        this.organisationImportedId = organisationImportedId;
    }

    public Boolean getOrganisationExternal() {
        return organisationExternal;
    }

    public void setOrganisationExternal(Boolean organisationExternal) {
        this.organisationExternal = organisationExternal;
    }

    public String getOrganisationNetexClass() {
        return organisationNetexClass;
    }

    public void setOrganisationNetexClass(String organisationNetexClass) {
        this.organisationNetexClass = organisationNetexClass;
    }

    public String getCompanyNumber() {
        return companyNumber;
    }

    public void setCompanyNumber(String companyNumber) {
        this.companyNumber = companyNumber;
    }

    public String getOrganisationName() {
        return organisationName;
    }

    public void setOrganisationName(String organisationName) {
        this.organisationName = organisationName;
    }

    public String getOrganisationShortName() {
        return organisationShortName;
    }

    public void setOrganisationShortName(String organisationShortName) {
        this.organisationShortName = organisationShortName;
    }

    public String getOrganisationLegalName() {
        return organisationLegalName;
    }

    public void setOrganisationLegalName(String organisationLegalName) {
        this.organisationLegalName = organisationLegalName;
    }

    public String getOrganisationTypes() {
        return organisationTypes;
    }

    public void setOrganisationTypes(String organisationTypes) {
        this.organisationTypes = organisationTypes;
    }

    public String getContactPerson() {
        return contactPerson;
    }

    public void setContactPerson(String contactPerson) {
        this.contactPerson = contactPerson;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getFax() {
        return fax;
    }

    public void setFax(String fax) {
        this.fax = fax;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getFurtherDetails() {
        return furtherDetails;
    }

    public void setFurtherDetails(String furtherDetails) {
        this.furtherDetails = furtherDetails;
    }

    public Boolean getTypeOfResponsibilityRoleExternal() {
        return typeOfResponsibilityRoleExternal;
    }

    public void setTypeOfResponsibilityRoleExternal(Boolean typeOfResponsibilityRoleExternal) {
        this.typeOfResponsibilityRoleExternal = typeOfResponsibilityRoleExternal;
    }

    public String getTypeOfResponsibilityRoleName() {
        return typeOfResponsibilityRoleName;
    }

    public void setTypeOfResponsibilityRoleName(String typeOfResponsibilityRoleName) {
        this.typeOfResponsibilityRoleName = typeOfResponsibilityRoleName;
    }

    public String getTypeOfResponsibilityRoleShortName() {
        return typeOfResponsibilityRoleShortName;
    }

    public void setTypeOfResponsibilityRoleShortName(String typeOfResponsibilityRoleShortName) {
        this.typeOfResponsibilityRoleShortName = typeOfResponsibilityRoleShortName;
    }

    public String getTypeOfResponsibilityRoleDescription() {
        return typeOfResponsibilityRoleDescription;
    }

    public void setTypeOfResponsibilityRoleDescription(String typeOfResponsibilityRoleDescription) {
        this.typeOfResponsibilityRoleDescription = typeOfResponsibilityRoleDescription;
    }

    public String getTypeOfResponsibilityRolePrivateCode() {
        return typeOfResponsibilityRolePrivateCode;
    }

    public void setTypeOfResponsibilityRolePrivateCode(String typeOfResponsibilityRolePrivateCode) {
        this.typeOfResponsibilityRolePrivateCode = typeOfResponsibilityRolePrivateCode;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ParkingResponsibilityRole that)) return false;
        return Objects.equals(responsibilitySetRole, that.responsibilitySetRole) && Objects.equals(stakeholderRoleTypes, that.stakeholderRoleTypes) && Objects.equals(dataRoleTypes, that.dataRoleTypes) && Objects.equals(typeOfResponsibilityRoleRef, that.typeOfResponsibilityRoleRef) && Objects.equals(roleDescription, that.roleDescription) && Objects.equals(typeOfResponsibilityRoleExternal, that.typeOfResponsibilityRoleExternal) && Objects.equals(typeOfResponsibilityRoleName, that.typeOfResponsibilityRoleName) && Objects.equals(typeOfResponsibilityRoleShortName, that.typeOfResponsibilityRoleShortName) && Objects.equals(typeOfResponsibilityRoleDescription, that.typeOfResponsibilityRoleDescription) && Objects.equals(typeOfResponsibilityRolePrivateCode, that.typeOfResponsibilityRolePrivateCode) && Objects.equals(operatorRef, that.operatorRef) && Objects.equals(organisationImportedId, that.organisationImportedId) && Objects.equals(organisationExternal, that.organisationExternal) && Objects.equals(organisationNetexClass, that.organisationNetexClass) && Objects.equals(companyNumber, that.companyNumber) && Objects.equals(organisationName, that.organisationName) && Objects.equals(organisationShortName, that.organisationShortName) && Objects.equals(organisationLegalName, that.organisationLegalName) && Objects.equals(organisationTypes, that.organisationTypes) && Objects.equals(contactPerson, that.contactPerson) && Objects.equals(email, that.email) && Objects.equals(phone, that.phone) && Objects.equals(fax, that.fax) && Objects.equals(url, that.url) && Objects.equals(furtherDetails, that.furtherDetails);
    }

    @Override
    public int hashCode() {
        return Objects.hash(responsibilitySetRole, stakeholderRoleTypes, dataRoleTypes, typeOfResponsibilityRoleRef, roleDescription, typeOfResponsibilityRoleExternal, typeOfResponsibilityRoleName, typeOfResponsibilityRoleShortName, typeOfResponsibilityRoleDescription, typeOfResponsibilityRolePrivateCode, operatorRef, organisationImportedId, organisationExternal, organisationNetexClass, companyNumber, organisationName, organisationShortName, organisationLegalName, organisationTypes, contactPerson, email, phone, fax, url, furtherDetails);
    }

    @Override
    public String toString() {
        return stakeholderRoleTypes + "/" + organisationImportedId + "/" + companyNumber;
    }
}

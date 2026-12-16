package org.rutebanken.tiamat.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.util.Objects;

@Embeddable
public class ValidityTriggerValue {

    @Column(name = "imported_id")
    private String importedId;

    @Column(name = "name")
    private String name;

    @Column(name = "description", length = 4000)
    private String description;

    @Column(name = "private_code")
    private String privateCode;

    @Column(name = "trigger_object_ref")
    private String triggerObjectRef;

    @Column(name = "trigger_object_ref_class")
    private String triggerObjectRefNameOfClass;

    @Column(name = "with_condition_ref")
    private String withConditionRef;

    @Column(name = "with_condition_ref_external")
    private Boolean withConditionRefExternal;

    public String getImportedId() {
        return importedId;
    }

    public void setImportedId(String importedId) {
        this.importedId = importedId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getPrivateCode() {
        return privateCode;
    }

    public void setPrivateCode(String privateCode) {
        this.privateCode = privateCode;
    }

    public String getTriggerObjectRef() {
        return triggerObjectRef;
    }

    public void setTriggerObjectRef(String triggerObjectRef) {
        this.triggerObjectRef = triggerObjectRef;
    }

    public String getTriggerObjectRefNameOfClass() {
        return triggerObjectRefNameOfClass;
    }

    public void setTriggerObjectRefNameOfClass(String triggerObjectRefNameOfClass) {
        this.triggerObjectRefNameOfClass = triggerObjectRefNameOfClass;
    }

    public String getWithConditionRef() {
        return withConditionRef;
    }

    public void setWithConditionRef(String withConditionRef) {
        this.withConditionRef = withConditionRef;
    }

    public Boolean getWithConditionRefExternal() {
        return withConditionRefExternal;
    }

    public void setWithConditionRefExternal(Boolean withConditionRefExternal) {
        this.withConditionRefExternal = withConditionRefExternal;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ValidityTriggerValue that)) return false;
        return Objects.equals(importedId, that.importedId) && Objects.equals(name, that.name)
                && Objects.equals(description, that.description) && Objects.equals(privateCode, that.privateCode)
                && Objects.equals(triggerObjectRef, that.triggerObjectRef)
                && Objects.equals(triggerObjectRefNameOfClass, that.triggerObjectRefNameOfClass)
                && Objects.equals(withConditionRef, that.withConditionRef)
                && Objects.equals(withConditionRefExternal, that.withConditionRefExternal);
    }

    @Override
    public int hashCode() {
        return Objects.hash(importedId, name, description, privateCode, triggerObjectRef, triggerObjectRefNameOfClass,
                withConditionRef, withConditionRefExternal);
    }

    @Override
    public String toString() {
        return importedId + "/" + triggerObjectRef + "/" + withConditionRef;
    }
}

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

import jakarta.persistence.Embeddable;

import java.util.Objects;

@Embeddable
public class PaymentByMobileStructure {

    protected String phoneNumberToPay;
    protected String supportPhoneNumber;
    protected String paymentUrl;
    protected String paymentAppDownloadUrl;

    public String getPhoneNumberToPay() {
        return phoneNumberToPay;
    }

    public void setPhoneNumberToPay(String value) {
        this.phoneNumberToPay = value;
    }

    public String getSupportPhoneNumber() {
        return supportPhoneNumber;
    }

    public void setSupportPhoneNumber(String value) {
        this.supportPhoneNumber = value;
    }

    public String getPaymentUrl() {
        return paymentUrl;
    }

    public void setPaymentUrl(String value) {
        this.paymentUrl = value;
    }

    public String getPaymentAppDownloadUrl() {
        return paymentAppDownloadUrl;
    }

    public void setPaymentAppDownloadUrl(String value) {
        this.paymentAppDownloadUrl = value;
    }

    public boolean isEmpty() {
        return phoneNumberToPay == null && supportPhoneNumber == null && paymentUrl == null && paymentAppDownloadUrl == null;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof PaymentByMobileStructure that)) return false;
        return Objects.equals(phoneNumberToPay, that.phoneNumberToPay)
                && Objects.equals(supportPhoneNumber, that.supportPhoneNumber)
                && Objects.equals(paymentUrl, that.paymentUrl)
                && Objects.equals(paymentAppDownloadUrl, that.paymentAppDownloadUrl);
    }

    @Override
    public int hashCode() {
        return Objects.hash(phoneNumberToPay, supportPhoneNumber, paymentUrl, paymentAppDownloadUrl);
    }
}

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

package org.rutebanken.tiamat.netex.mapping.mapper;

import ma.glasnost.orika.CustomMapper;
import ma.glasnost.orika.MappingContext;
import org.apache.commons.lang3.StringUtils;
import org.rutebanken.netex.model.CountryRef;
import org.rutebanken.netex.model.IanaCountryTldEnumeration;
import org.rutebanken.netex.model.MultilingualString;
import org.rutebanken.netex.model.PostalAddress;

public class PostalAddressMapper extends CustomMapper<PostalAddress, org.rutebanken.tiamat.model.PostalAddress> {

    @Override
    public void mapAtoB(PostalAddress netexPostalAddress, org.rutebanken.tiamat.model.PostalAddress tiamatPostalAddress, MappingContext context) {
        super.mapAtoB(netexPostalAddress, tiamatPostalAddress, context);
        tiamatPostalAddress.setTown(valueOf(netexPostalAddress.getTown()));
        tiamatPostalAddress.setStreet(valueOf(netexPostalAddress.getStreet()));
        tiamatPostalAddress.setAddressLine2(valueOf(netexPostalAddress.getAddressLine2()));
        tiamatPostalAddress.setBuildingName(valueOf(netexPostalAddress.getBuildingName()));
        tiamatPostalAddress.setSuburb(valueOf(netexPostalAddress.getSuburb()));
        tiamatPostalAddress.setCountryName(valueOf(netexPostalAddress.getCountryName()));
        if (netexPostalAddress.getCountryRef() != null) {
            tiamatPostalAddress.setCountryRef(netexPostalAddress.getCountryRef().getRef() != null ?
                    netexPostalAddress.getCountryRef().getRef().value() : netexPostalAddress.getCountryRef().getValue());
        }
    }

    @Override
    public void mapBtoA(org.rutebanken.tiamat.model.PostalAddress tiamatPostalAddress, PostalAddress netexPostalAddress, MappingContext context) {
        super.mapBtoA(tiamatPostalAddress, netexPostalAddress, context);
        netexPostalAddress.setStreet(multilingual(tiamatPostalAddress.getStreet()));
        netexPostalAddress.setTown(multilingual(tiamatPostalAddress.getTown()));
        netexPostalAddress.setAddressLine2(multilingual(tiamatPostalAddress.getAddressLine2()));
        netexPostalAddress.setBuildingName(multilingual(tiamatPostalAddress.getBuildingName()));
        netexPostalAddress.setSuburb(multilingual(tiamatPostalAddress.getSuburb()));
        netexPostalAddress.setCountryName(multilingual(tiamatPostalAddress.getCountryName()));
        if (StringUtils.isNotBlank(tiamatPostalAddress.getCountryRef())) {
            CountryRef countryRef = new CountryRef();
            try {
                countryRef.setRef(IanaCountryTldEnumeration.fromValue(tiamatPostalAddress.getCountryRef()));
            } catch (IllegalArgumentException e) {
                countryRef.setValue(tiamatPostalAddress.getCountryRef());
            }
            netexPostalAddress.setCountryRef(countryRef);
        }
    }

    private static String valueOf(MultilingualString multilingualString) {
        return multilingualString == null ? null : StringUtils.trimToNull(multilingualString.getValue());
    }

    private static MultilingualString multilingual(String value) {
        return StringUtils.isBlank(value) ? null : new MultilingualString().withValue(value);
    }
}

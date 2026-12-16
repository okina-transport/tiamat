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

package org.rutebanken.tiamat.rest.graphql.mappers;

import org.rutebanken.tiamat.model.*;
import org.springframework.stereotype.Component;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static org.rutebanken.tiamat.rest.graphql.GraphQLNames.*;
import static org.rutebanken.tiamat.rest.graphql.mappers.EmbeddableMultilingualStringMapper.getEmbeddableString;
import static org.rutebanken.tiamat.rest.graphql.mappers.PrivateCodeMapper.getPrivateCodeStructure;

@Component(value = "GraphQLPlaceEquipmentMapper")
public class PlaceEquipmentMapper {

    public Optional<PlaceEquipment> map(Map input) {
        if (input.get(PLACE_EQUIPMENTS) != null) {
            PlaceEquipment equipments = new PlaceEquipment();

            Map<String, Object> equipmentInput = (Map) input.get(PLACE_EQUIPMENTS);

            if (equipmentInput.get(SANITARY_EQUIPMENT) != null) {

                List equipment = (List) equipmentInput.get(SANITARY_EQUIPMENT);
                for (Object item : equipment) {
                    Map<String, Object> sanitaryEquipment = (Map<String, Object>) item;

                    SanitaryEquipment toalett = new SanitaryEquipment();
                    toalett.setNumberOfToilets((BigInteger) sanitaryEquipment.get(NUMBER_OF_TOILETS));
                    toalett.setGender((GenderLimitationEnumeration) sanitaryEquipment.get(GENDER));
                    equipments.getInstalledEquipment().add(toalett);
                }
            }

            if (equipmentInput.get(SHELTER_EQUIPMENT) != null) {

                List equipment = (List) equipmentInput.get(SHELTER_EQUIPMENT);
                for (Object item : equipment) {
                    Map<String, Object> shelterEquipment = (Map<String, Object>) item;
                    ShelterEquipment leskur = new ShelterEquipment();
                    leskur.setEnclosed((Boolean) shelterEquipment.get(ENCLOSED));
                    leskur.setSeats((BigInteger) shelterEquipment.get(SEATS));
                    leskur.setStepFree((Boolean) shelterEquipment.get(STEP_FREE));
                    equipments.getInstalledEquipment().add(leskur);
                }
            }

            if (equipmentInput.get(CYCLE_STORAGE_EQUIPMENT) != null) {

                List equipment = (List) equipmentInput.get(CYCLE_STORAGE_EQUIPMENT);
                for (Object item : equipment) {
                    Map<String, Object> cycleStorageEquipment = (Map<String, Object>) item;
                    CycleStorageEquipment sykkelskur = new CycleStorageEquipment();
                    sykkelskur.setNumberOfSpaces((BigInteger) cycleStorageEquipment.get(NUMBER_OF_SPACES));
                    sykkelskur.setCycleStorageType((CycleStorageEnumeration) cycleStorageEquipment.get(CYCLE_STORAGE_TYPE));
                    equipments.getInstalledEquipment().add(sykkelskur);
                }
            }

            if (equipmentInput.get(WAITING_ROOM_EQUIPMENT) != null) {

                List equipment = (List) equipmentInput.get(WAITING_ROOM_EQUIPMENT);
                for (Object item : equipment) {
                    Map<String, Object> waitingRoomEquipment = (Map<String, Object>) item;
                    WaitingRoomEquipment venterom = new WaitingRoomEquipment();
                    venterom.setSeats((BigInteger) waitingRoomEquipment.get(SEATS));
                    venterom.setHeated((Boolean) waitingRoomEquipment.get(HEATED));
                    venterom.setStepFree((Boolean) waitingRoomEquipment.get(STEP_FREE));
                    equipments.getInstalledEquipment().add(venterom);
                }
            }

            if (equipmentInput.get(TICKETING_EQUIPMENT) != null) {

                List equipment = (List) equipmentInput.get(TICKETING_EQUIPMENT);
                for (Object item : equipment) {
                    Map<String, Object> ticketingEquipment = (Map<String, Object>) item;
                    TicketingEquipment billettAutomat = new TicketingEquipment();
                    billettAutomat.setTicketOffice((Boolean) ticketingEquipment.get(TICKET_OFFICE));
                    billettAutomat.setTicketMachines((Boolean) ticketingEquipment.get(TICKET_MACHINES));
                    billettAutomat.setNumberOfMachines((BigInteger) ticketingEquipment.get(NUMBER_OF_MACHINES));
                    equipments.getInstalledEquipment().add(billettAutomat);
                }
            }

            if (equipmentInput.get(GENERAL_SIGN) != null) {

                List equipment = (List) equipmentInput.get(GENERAL_SIGN);
                for (Object item : equipment) {

                    Map<String, Object> generalSignEquipment = (Map<String, Object>) item;

                    GeneralSign skilt = new GeneralSign();
                    skilt.setPrivateCode(getPrivateCodeStructure((Map) generalSignEquipment.get(PRIVATE_CODE)));
                    skilt.setContent(getEmbeddableString((Map) generalSignEquipment.get(CONTENT)));
                    skilt.setSignContentType((SignContentEnumeration) generalSignEquipment.get(SIGN_CONTENT_TYPE));
                    equipments.getInstalledEquipment().add(skilt);
                }
            }
            return Optional.of(equipments);
        }
        return Optional.empty();
    }

    @SuppressWarnings("unchecked")
    public boolean merge(Map input, PlaceEquipment existing) {
        if (input.get(PLACE_EQUIPMENTS) == null) {
            return false;
        }
        Map<String, Object> equipmentInput = (Map<String, Object>) input.get(PLACE_EQUIPMENTS);

        mergeType(equipmentInput, SANITARY_EQUIPMENT, existing, SanitaryEquipment.class, SanitaryEquipment::new, (item, equipment) -> {
            setIfPresent(item, NUMBER_OF_TOILETS, v -> equipment.setNumberOfToilets((BigInteger) v));
            setIfPresent(item, GENDER, v -> equipment.setGender((GenderLimitationEnumeration) v));
        });
        mergeType(equipmentInput, SHELTER_EQUIPMENT, existing, ShelterEquipment.class, ShelterEquipment::new, (item, equipment) -> {
            setIfPresent(item, ENCLOSED, v -> equipment.setEnclosed((Boolean) v));
            setIfPresent(item, SEATS, v -> equipment.setSeats((BigInteger) v));
            setIfPresent(item, STEP_FREE, v -> equipment.setStepFree((Boolean) v));
        });
        mergeType(equipmentInput, CYCLE_STORAGE_EQUIPMENT, existing, CycleStorageEquipment.class, CycleStorageEquipment::new, (item, equipment) -> {
            setIfPresent(item, NUMBER_OF_SPACES, v -> equipment.setNumberOfSpaces((BigInteger) v));
            setIfPresent(item, CYCLE_STORAGE_TYPE, v -> equipment.setCycleStorageType((CycleStorageEnumeration) v));
        });
        mergeType(equipmentInput, WAITING_ROOM_EQUIPMENT, existing, WaitingRoomEquipment.class, WaitingRoomEquipment::new, (item, equipment) -> {
            setIfPresent(item, SEATS, v -> equipment.setSeats((BigInteger) v));
            setIfPresent(item, HEATED, v -> equipment.setHeated((Boolean) v));
            setIfPresent(item, STEP_FREE, v -> equipment.setStepFree((Boolean) v));
        });
        mergeType(equipmentInput, TICKETING_EQUIPMENT, existing, TicketingEquipment.class, TicketingEquipment::new, (item, equipment) -> {
            setIfPresent(item, TICKET_OFFICE, v -> equipment.setTicketOffice((Boolean) v));
            setIfPresent(item, TICKET_MACHINES, v -> equipment.setTicketMachines((Boolean) v));
            setIfPresent(item, NUMBER_OF_MACHINES, v -> equipment.setNumberOfMachines((BigInteger) v));
        });
        mergeType(equipmentInput, GENERAL_SIGN, existing, GeneralSign.class, GeneralSign::new, (item, equipment) -> {
            setIfPresent(item, PRIVATE_CODE, v -> equipment.setPrivateCode(getPrivateCodeStructure((Map) v)));
            setIfPresent(item, CONTENT, v -> equipment.setContent(getEmbeddableString((Map) v)));
            setIfPresent(item, SIGN_CONTENT_TYPE, v -> equipment.setSignContentType((SignContentEnumeration) v));
        });
        return true;
    }

    @SuppressWarnings("unchecked")
    private <T extends InstalledEquipment_VersionStructure> void mergeType(Map<String, Object> equipmentInput, String key, PlaceEquipment existing,
                                                                           Class<T> type, Supplier<T> factory, BiConsumer<Map<String, Object>, T> applier) {
        List<Map<String, Object>> items = (List<Map<String, Object>>) equipmentInput.get(key);
        if (items == null) {
            return;
        }
        List<T> existingOfType = new ArrayList<>();
        existing.getInstalledEquipment().stream().filter(type::isInstance).map(type::cast).forEach(existingOfType::add);

        for (int i = 0; i < items.size(); i++) {
            T equipment = i < existingOfType.size() ? existingOfType.get(i) : factory.get();
            applier.accept(items.get(i), equipment);
            if (i >= existingOfType.size()) {
                existing.getInstalledEquipment().add(equipment);
            }
        }
        for (int i = items.size(); i < existingOfType.size(); i++) {
            existing.getInstalledEquipment().remove(existingOfType.get(i));
        }
    }

    private static void setIfPresent(Map<String, Object> item, String key, Consumer<Object> setter) {
        if (item.containsKey(key)) {
            setter.accept(item.get(key));
        }
    }
}

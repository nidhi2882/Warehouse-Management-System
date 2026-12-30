package com.storesync.warehouse;

import com.storesync.common.api.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/reference")
public class LocationMetadataController {

    private static final List<StateCitiesOption> STATES_AND_CITIES = List.of(
            new StateCitiesOption("Maharashtra", List.of("Mumbai", "Pune", "Nagpur", "Nashik", "Thane")),
            new StateCitiesOption("Karnataka", List.of("Bengaluru", "Mysuru", "Mangaluru", "Hubballi")),
            new StateCitiesOption("Delhi", List.of("New Delhi")),
            new StateCitiesOption("Gujarat", List.of("Ahmedabad", "Surat", "Vadodara", "Rajkot")),
            new StateCitiesOption("Tamil Nadu", List.of("Chennai", "Coimbatore", "Madurai")),
            new StateCitiesOption("Telangana", List.of("Hyderabad", "Warangal")),
            new StateCitiesOption("West Bengal", List.of("Kolkata", "Siliguri")),
            new StateCitiesOption("Rajasthan", List.of("Jaipur", "Udaipur", "Jodhpur")),
            new StateCitiesOption("Uttar Pradesh", List.of("Noida", "Lucknow", "Kanpur"))
    );

    @GetMapping("/locations")
    public ApiResponse<List<StateCitiesOption>> getStatesAndCities() {
        return ApiResponse.ok(STATES_AND_CITIES);
    }

    public record StateCitiesOption(String state, List<String> cities) {
    }
}

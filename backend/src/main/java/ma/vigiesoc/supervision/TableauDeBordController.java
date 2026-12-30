package ma.vigiesoc.supervision;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class TableauDeBordController {

    private final TableauDeBordService service;

    TableauDeBordController(TableauDeBordService service) {
        this.service = service;
    }

    @GetMapping("/api/tableau-de-bord")
    TableauDeBordDto lire() {
        return service.lire();
    }
}

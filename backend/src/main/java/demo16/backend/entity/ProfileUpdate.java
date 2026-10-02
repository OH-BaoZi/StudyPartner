package demo16.backend.entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class ProfileUpdate {
    private boolean updated;
    private List<String> newWeaknesses;
    private List<String> newStrengths;
}

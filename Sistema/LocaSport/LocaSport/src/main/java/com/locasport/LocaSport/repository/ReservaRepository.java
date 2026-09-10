import com.locasport.LocaSport.repository;
import com.locasport.LocaSport.model.Reserva;
import org.springframework.data.jpa.repository.JpaRepository;

public interface Reserva extends JpaRepository<Reserva, Long> {
    
}
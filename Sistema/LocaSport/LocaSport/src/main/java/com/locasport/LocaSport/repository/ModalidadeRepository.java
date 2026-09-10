import com.locasport.LocaSport.repository;
import com.locasport.LocaSport.model.Modalidade;
import org.springframework.data.jpa.repository.JpaRepository;


public interface ModalidadeRepository extends JpaRepository<Modalidade, Long>{

    
}
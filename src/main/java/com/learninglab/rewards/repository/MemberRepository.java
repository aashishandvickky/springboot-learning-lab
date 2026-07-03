package com.learninglab.rewards.repository;

import com.learninglab.rewards.domain.Member;
import com.learninglab.rewards.domain.Tier;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * ═══════════════════════════════════════════════════════════════════════
 * 📖 BEGINNER'S MAP — MemberRepository (Spring Data JPA repository)
 *
 * THE MAGIC TO UNDERSTAND: this is an INTERFACE with no implementation
 * anywhere in the project — yet you can inject it and call its methods.
 * At startup, Spring Data generates the implementation for you.
 *
 * Extending JpaRepository<Member, Long> gives ~20 methods for free:
 * save(), findById(), findAll(), deleteById(), count(), existsById()…
 * (Member = the entity it manages, Long = the type of its @Id.)
 *
 * THREE WAYS TO ADD YOUR OWN QUERIES (all three shown below):
 * ① DERIVED QUERY — Spring parses the METHOD NAME and writes the query.
 * ② @Query with JPQL — you write the query against ENTITIES, not tables.
 * ③ @Query(nativeQuery) — raw SQL, for when you truly need it.
 *
 * Angular-world analogy: this is your "data service", except the framework
 * writes the service body. Watch the console with show-sql on to see
 * exactly what SQL each one becomes.
 * ═══════════════════════════════════════════════════════════════════════
 */
public interface MemberRepository extends JpaRepository<Member, Long> {

    // ① DERIVED: "findByEmail" → SELECT * FROM members WHERE email = ?
    //    Optional<> because there may be no such member — forces callers
    //    to handle "not found" instead of getting a surprise null.
    Optional<Member> findByEmail(String email);

    // ① DERIVED, fancier: name parsing handles conditions and ordering.
    //    → WHERE tier = ? ORDER BY points DESC
    List<Member> findByTierOrderByPointsDesc(Tier tier);

    // ② JPQL: looks like SQL but 'Member'/'points' are the CLASS and FIELD
    //    names, not table/column names. Portable across databases.
    @Query("select m from Member m where m.points >= :minPoints order by m.points desc")
    List<Member> findBigSpenders(@Param("minPoints") int minPoints);

    // ③ NATIVE SQL: tied to the actual schema (and possibly to one DB
    //    vendor). Use sparingly — you lose portability and entity mapping
    //    conveniences. Shown here so you recognize it in real codebases.
    @Query(value = "select count(*) from members where tier = :tier", nativeQuery = true)
    long countMembersInTier(@Param("tier") String tier);
}

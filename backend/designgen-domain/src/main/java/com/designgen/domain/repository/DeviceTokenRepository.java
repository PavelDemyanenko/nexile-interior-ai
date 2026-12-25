package com.designgen.domain.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.designgen.domain.model.DeviceToken;

public interface DeviceTokenRepository extends JpaRepository<DeviceToken, Long> {

    List<DeviceToken> findByUserId(String userId);

    Optional<DeviceToken> findByToken(String token);

    /**
     * Reassigns an existing token row to its current owner - a token always belongs to exactly one
     * account, so re-registering it under a different userId (re-login as another account on the
     * same device) must overwrite ownership rather than leave the previous owner still receiving
     * push meant for whoever is logged in now. Returns 0 if no row exists yet for this token, in
     * which case the caller inserts a new one (see DeviceTokenService.registerToken).
     */
    @Modifying
    @Transactional
    @Query("UPDATE DeviceToken d SET d.userId = :userId, d.platform = :platform, "
        + "d.updatedAt = CURRENT_TIMESTAMP WHERE d.token = :token")
    int updateOwner(@Param("token") String token, @Param("userId") String userId, @Param("platform") String platform);

    void deleteByUserIdAndToken(String userId, String token);

    @Modifying
    @Transactional
    @Query("DELETE FROM DeviceToken d WHERE d.userId = :userId")
    int deleteAllByUserId(@Param("userId") String userId);
}

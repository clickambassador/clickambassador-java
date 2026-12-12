package com.clickambassador;

import com.fasterxml.jackson.core.type.TypeReference;
import java.util.List;

/**
 * One operation of the API as the OpenAPI document describes it. The constants are in {@link Operations}.
 *
 * @param id the operation id, such as {@code campaigns.create}
 * @param type what the call returns
 * @param unwrap whether the call returns the {@code data} of the response and not the whole body
 * @param mutates whether it changes something; such calls carry an Idempotency-Key
 * @param idempotent whether repeating the same input lands on the same state
 * @param destructive whether it deletes or irreversibly ends something
 * @param moneyMovement whether it moves money (needs the {@code money:write} scope too)
 * @param dryRun whether it accepts {@link RequestOptions.Builder#dryRun(boolean)}
 * @param isPublic whether it needs no credentials
 * @param hasBody whether it takes a JSON body
 * @param csv whether it can also answer as CSV
 * @param audience {@code business}, {@code creator} or {@code any}
 * @param scopes the scopes the token must hold
 * @param pageParam the query parameter that moves through pages ({@code offset} or {@code page}), or null
 */
public record Operation<T>(
    String id,
    String method,
    String path,
    TypeReference<T> type,
    boolean unwrap,
    boolean mutates,
    boolean idempotent,
    boolean destructive,
    boolean moneyMovement,
    boolean dryRun,
    boolean isPublic,
    boolean hasBody,
    boolean csv,
    String audience,
    List<String> scopes,
    List<String> pathParams,
    List<String> queryParams,
    String pageParam) {}

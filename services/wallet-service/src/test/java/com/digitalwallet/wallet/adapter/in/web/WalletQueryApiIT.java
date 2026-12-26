package com.digitalwallet.wallet.adapter.in.web;

import static com.digitalwallet.wallet.WalletFixture.vnd;
import static com.digitalwallet.wallet.adapter.in.web.ApiClient.assertProblem;
import static org.assertj.core.api.Assertions.assertThat;

import com.digitalwallet.wallet.TestIdentity;
import com.digitalwallet.wallet.WalletFixture;
import com.digitalwallet.wallet.WalletIntegrationTest;
import com.digitalwallet.wallet.application.port.in.TransferMoneyCommand;
import com.digitalwallet.wallet.application.port.in.TransferMoneyUseCase;
import com.digitalwallet.wallet.application.port.in.TransferView;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@WalletIntegrationTest
class WalletQueryApiIT {

    private static final String WALLET = "/v1/wallets/me";
    private static final String ENTRIES = "/v1/wallets/me/entries";

    @Autowired private ApiClient api;
    @Autowired private WalletFixture wallets;
    @Autowired private TransferMoneyUseCase transferMoney;

    private UUID sender;
    private UUID receiver;

    @BeforeEach
    void createWallets() {
        sender = wallets.userWithBalance(100_000);
        receiver = wallets.userWithBalance(0);
    }

    @Test
    void showsOwnWallet() {
        assertThat(getAs(sender, WALLET))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo(
                        """
                        {"status":"ACTIVE","currency":"VND","availableBalance":100000,
                         "heldBalance":0}
                        """);
    }

    @Test
    void historyShowsEachSideItsOwnView() {
        TransferView transfer = transfer(30_000);

        assertThat(getAs(sender, ENTRIES))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo(
                        """
                        {"items":[
                          {"type":"TRANSFER","direction":"OUT","amount":30000,"currency":"VND",
                           "balanceAfter":70000,"referenceId":"%s","createdAt":"%s"},
                          {"type":"TOPUP","direction":"IN","amount":100000,"currency":"VND",
                           "balanceAfter":100000}],
                         "nextCursor":null}
                        """
                                .formatted(transfer.id(), entryTime(transfer)));
        assertThat(getAs(receiver, ENTRIES))
                .bodyJson()
                .isLenientlyEqualTo(
                        """
                        {"items":[{"type":"TRANSFER","direction":"IN","amount":30000,
                                   "balanceAfter":30000}],
                         "nextCursor":null}
                        """);
    }

    @Test
    void pagesNeitherRepeatNorSkipWhenNewEntriesArrive() {
        for (int i = 0; i < 4; i++) {
            transfer(1_000);
        }
        List<String> expected = idsOf(getAs(sender, ENTRIES));

        List<String> seen = new ArrayList<>();
        String cursor = null;
        do {
            String page = cursor == null ? "?limit=2" : "?limit=2&cursor=" + cursor;
            MvcTestResult result = getAs(sender, ENTRIES + page);
            seen.addAll(idsOf(result));
            cursor = JsonPath.read(bodyOf(result), "$.nextCursor");
            transfer(1_000);
        } while (cursor != null);

        assertThat(expected).hasSize(5);
        assertThat(seen).isEqualTo(expected);
    }

    @Test
    void lastFullPageHasNoCursor() {
        transfer(1_000);

        assertThat(getAs(sender, ENTRIES + "?limit=2"))
                .bodyJson()
                .extractingPath("$.nextCursor")
                .isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"limit=0", "limit=101", "limit=x", "cursor=!!", "cursor=YWJj"})
    void rejectsInvalidPaging(String query) {
        assertProblem(getAs(sender, ENTRIES + "?" + query), 400, "VALIDATION_ERROR");
    }

    @Test
    void bothPartiesSeeTheTransferAndNobodyElseDoes() {
        TransferView transfer = transfer(30_000);
        String path = "/v1/transfers/" + transfer.id();
        UUID stranger = wallets.userWithBalance(0);

        for (UUID party : List.of(sender, receiver)) {
            assertThat(getAs(party, path))
                    .hasStatusOk()
                    .bodyJson()
                    .isLenientlyEqualTo(
                            """
                            {"id":"%s","status":"COMPLETED","fromUserId":"%s","toUserId":"%s",
                             "amount":30000,"currency":"VND","note":"lunch","createdAt":"%s"}
                            """
                                    .formatted(
                                            transfer.id(), sender, receiver, transfer.createdAt()));
        }
        assertProblem(getAs(stranger, path), 404, "RESOURCE_NOT_FOUND");
        assertProblem(
                getAs(sender, "/v1/transfers/" + UUID.randomUUID()), 404, "RESOURCE_NOT_FOUND");
    }

    @Test
    void userWithoutWalletGets404() {
        UUID nobody = UUID.randomUUID();

        assertProblem(getAs(nobody, WALLET), 404, "RESOURCE_NOT_FOUND");
        assertProblem(getAs(nobody, ENTRIES), 404, "RESOURCE_NOT_FOUND");
    }

    @ParameterizedTest
    @ValueSource(strings = {WALLET, ENTRIES, "/v1/transfers/c1a7e1de-55cb-4d0b-a1f4-0d9f4f0f1c33"})
    void requiresUserToken(String path) {
        assertProblem(api.getWithoutToken(path), 401, "UNAUTHENTICATED");
        assertProblem(
                api.get(path, TestIdentity.serviceToken("wallet.topups.write")), 403, "FORBIDDEN");
    }

    private TransferView transfer(long amount) {
        return transferMoney
                .transfer(
                        new TransferMoneyCommand(
                                sender,
                                receiver,
                                vnd(amount),
                                "lunch",
                                UUID.randomUUID().toString()))
                .transfer();
    }

    private String entryTime(TransferView transfer) {
        return wallets.ownerJdbc()
                .sql("SELECT created_at FROM ledger_transactions WHERE reference_id = :id")
                .param("id", transfer.id())
                .query((row, rowNumber) -> row.getTimestamp("created_at").toInstant().toString())
                .single();
    }

    private MvcTestResult getAs(UUID userId, String path) {
        return api.get(path, TestIdentity.userToken(userId));
    }

    private static List<String> idsOf(MvcTestResult result) {
        return JsonPath.read(bodyOf(result), "$.items[*].id");
    }

    private static String bodyOf(MvcTestResult result) {
        return new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
    }
}

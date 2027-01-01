-- The HR director may type a short reason after pressing Reject in the bot: one more dialogue step.
-- The check only gets wider (as in V154); no row changes.
ALTER TABLE "BotConversation" DROP CONSTRAINT "BotConversation_state_check";
ALTER TABLE "BotConversation"
    ADD CONSTRAINT "BotConversation_state_check"
    CHECK (state IN ('SHIFT_REASON', 'SHIFT_DATE', 'HR_VACATION_FROM', 'HR_VACATION_TO', 'REJECT_REASON'));

ALTER TABLE premiere_commands
    DROP CONSTRAINT premiere_commands_action_check,
    ADD CONSTRAINT premiere_commands_action_check
        CHECK (action IN ('START', 'PAUSE', 'RESUME', 'CANCEL', 'RETRY_PREPARATION'));

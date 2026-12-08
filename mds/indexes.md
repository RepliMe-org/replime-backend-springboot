idx_session_chatbot_user_lastmsg	chatbot_id, user_id, last_message_at DESC	Composite B-tree	Most useful for retrieving a chatbot user’s sessions ordered by latest message
idx_session_chatbot_id	chatbot_id	Single-column B-tree	Likely redundant because it is the first column of the composite index
idx_session_user_id	user_id	Single-column B-tree	Useful for queries filtering only by user
idx_message_session_id	session_id	Single-column B-tree	Likely redundant because it is the first column of the next composite index
idx_message_session_sent	session_id, sent_at ASC	Composite B-tree	Most useful for loading messages in chronological order
idx_message_class_id	message_class_id	Single-column B-tree	Useful for classification-based lookups
idx_message_intent	intent	Single-column B-tree	Useful only if intent-filtered queries are selective
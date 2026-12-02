------------------------------ MODULE BookOwner ------------------------------
(***************************************************************************)
(* 가계부 한 권의 OWNER 규칙. 약속: 가계부에는 늘 OWNER 가 정확히 한 명 있다.   *)
(* 깨지면 아무도 초대 · 추방 · 가계부 삭제 · 편한가계부 동기화(requireOwner)를  *)
(* 할 수 없는 가계부가 남는다.                                                *)
(*                                                                         *)
(* 대응 코드(bluesky-api-bookkeeping):                                       *)
(*   MemberService.transferOwner  -> Transfer* 단계                          *)
(*   MemberService.remove(본인)    -> Leave* 단계                             *)
(*   MemberService.remove(남)      -> Kick* 단계                              *)
(*   BookAccess.requireMember/requireOwner -> 각 요청의 첫 SELECT              *)
(*   BookMemberRepository.updateRole/delete -> UPDATE/DELETE 한 문장           *)
(*   schema uk_bookMember_owner    -> PromoteWaits / OwnerConflict           *)
(*                                                                         *)
(* DB 는 PostgreSQL READ COMMITTED(기본값). 한 단계 = SQL 한 문장.             *)
(*   - SELECT 는 그 순간 커밋된 값 + 자기 트랜잭션이 쓴 값을 본다.             *)
(*   - UPDATE/DELETE 는 남이 잠근 행이면 기다리고, 풀린 뒤 최신 커밋 값에        *)
(*     다시 적용한다. 행이 없어졌으면 0 행(예외 없음).                         *)
(*   - 커밋 전 쓴 값은 남에게 안 보이고, 실패하면 모두 되돌린다.               *)
(***************************************************************************)
EXTENDS FiniteSets

CONSTANTS Users, Slots

NONE == "none"
MEMBER == "MEMBER"
OWNER == "OWNER"
KEEP == "-"            \* 이 트랜잭션이 그 행을 건드리지 않음
Roles == {NONE, MEMBER, OWNER}

VARIABLES
  committed,  \* 커밋된 BookMember 행: 사용자 -> 역할(NONE = 행 없음)
  pc,         \* 요청 슬롯(동시에 처리 중인 HTTP 요청) 별 진행 단계
  req,        \* 슬롯의 요청 [kind, actor, target]
  writes      \* 슬롯의 커밋 전 쓰기: 사용자 -> 역할 또는 KEEP. KEEP 이 아니면 그 행을 잠금

vars == <<committed, pc, req, writes>>

NoWrites == [u \in Users |-> KEEP]
Idle == <<"none", "none", "none">>

\* 슬롯 s 가 보는 행 u: 자기 쓰기가 있으면 그것, 없으면 커밋된 값
View(s, u) == IF writes[s][u] # KEEP THEN writes[s][u] ELSE committed[u]
LockedByOther(s, u) == \E o \in Slots \ {s} : writes[o][u] # KEEP

Init ==
  /\ committed \in {c \in [Users -> Roles] :
                      Cardinality({u \in Users : c[u] = OWNER}) = 1}
  /\ pc = [s \in Slots |-> "idle"]
  /\ req = [s \in Slots |-> Idle]
  /\ writes = [s \in Slots |-> NoWrites]

\* 요청이 예외로 끝남: 트랜잭션 롤백
Abort(s) ==
  /\ pc' = [pc EXCEPT ![s] = "idle"]
  /\ req' = [req EXCEPT ![s] = Idle]
  /\ writes' = [writes EXCEPT ![s] = NoWrites]
  /\ UNCHANGED committed

Goto(s, step) == pc' = [pc EXCEPT ![s] = step]

\* UPDATE/DELETE 한 문장. 행이 없으면 0 행이라 아무것도 안 쓴다.
WriteRow(s, u, role) ==
  writes' = [writes EXCEPT ![s][u] = IF View(s, u) = NONE THEN KEEP ELSE role]

Commit(s) ==
  /\ pc[s] = "commit"
  /\ committed' = [u \in Users |->
                     IF writes[s][u] # KEEP THEN writes[s][u] ELSE committed[u]]
  /\ pc' = [pc EXCEPT ![s] = "idle"]
  /\ req' = [req EXCEPT ![s] = Idle]
  /\ writes' = [writes EXCEPT ![s] = NoWrites]

-----------------------------------------------------------------------------
(* MemberService.transferOwner *)

\* bookAccess.requireOwner(bookId, userId). 첫 SELECT 에서 실패하는 요청은 아무것도 안 바꾸니 모델에서 뺀다(이하 *Check 같음).
TransferCheckOwner(s) ==
  /\ pc[s] = "idle"
  /\ \E a \in Users : \E t \in Users \ {a} :
       /\ View(s, a) = OWNER
       /\ req' = [req EXCEPT ![s] = <<"transfer", a, t>>]
       /\ Goto(s, "transferReadTarget")
       /\ UNCHANGED <<committed, writes>>

\* bookMemberRepository.findByBookIdAndUserId(bookId, targetUserId).orElseThrow(NOT_EXIST_MEMBER)
TransferReadTarget(s) ==
  /\ pc[s] = "transferReadTarget"
  /\ IF View(s, req[s][3]) # NONE
       THEN /\ Goto(s, "transferDemote") /\ UNCHANGED <<committed, req, writes>>
       ELSE Abort(s)

\* bookMemberRepository.updateRole(bookId, userId, MEMBER)
TransferDemote(s) ==
  /\ pc[s] = "transferDemote"
  /\ ~LockedByOther(s, req[s][2])
  /\ WriteRow(s, req[s][2], MEMBER)
  /\ Goto(s, "transferPromote")
  /\ UNCHANGED <<committed, req>>

\* uk_bookMember_owner: 다른 행을 OWNER 로 두었거나 OWNER 행을 바꾸는 중인 트랜잭션이 있으면 기다린다
PromoteWaits(s, t) ==
  \E o \in Slots \ {s}, v \in Users \ {t} :
    writes[o][v] # KEEP /\ (writes[o][v] = OWNER \/ committed[v] = OWNER)
OwnerConflict(s, t) == \E v \in Users \ {t} : View(s, v) = OWNER

\* bookMemberRepository.updateRole(bookId, targetUserId, OWNER) == 0 이면 NOT_EXIST_MEMBER
TransferPromote(s) ==
  LET t == req[s][3] IN
  /\ pc[s] = "transferPromote"
  /\ ~LockedByOther(s, t)
  /\ ~PromoteWaits(s, t)
  /\ IF View(s, t) = NONE \/ OwnerConflict(s, t)
       THEN Abort(s)   \* 0 행 -> NOT_EXIST_MEMBER, 유니크 위반 -> DataIntegrityViolationException. 둘 다 롤백
       ELSE /\ WriteRow(s, t, OWNER)
            /\ Goto(s, "commit")
            /\ UNCHANGED <<committed, req>>

-----------------------------------------------------------------------------
(* MemberService.remove, 본인(나가기) *)

\* bookAccess.requireMember + OWNER 면 OWNER_CANNOT_LEAVE
LeaveCheck(s) ==
  /\ pc[s] = "idle"
  /\ \E a \in Users :
       /\ View(s, a) = MEMBER
       /\ req' = [req EXCEPT ![s] = <<"leave", a, a>>]
       /\ Goto(s, "leaveDelete")
       /\ UNCHANGED <<committed, writes>>

\* bookMemberRepository.deleteMember(bookId, userId): MEMBER 행만 지운다. 0 행이고 행이 남아 있으면(OWNER 가 됨)
\* OWNER_CANNOT_LEAVE 로 롤백하지만, 쓴 것이 없어 커밋과 결과가 같으니 그대로 commit 으로 간다.
LeaveDelete(s) ==
  /\ pc[s] = "leaveDelete"
  /\ ~LockedByOther(s, req[s][2])
  /\ writes' = [writes EXCEPT ![s][req[s][2]] =
                   IF View(s, req[s][2]) = MEMBER THEN NONE ELSE KEEP]
  /\ Goto(s, "commit")
  /\ UNCHANGED <<committed, req>>

-----------------------------------------------------------------------------
(* MemberService.remove, 남(추방) *)

\* bookAccess.requireMember + bookAccess.requireOwner(같은 행 두 번 읽기를 한 번으로 합침)
KickCheck(s) ==
  /\ pc[s] = "idle"
  /\ \E a \in Users : \E t \in Users \ {a} :
       /\ View(s, a) = OWNER
       /\ req' = [req EXCEPT ![s] = <<"kick", a, t>>]
       /\ Goto(s, "kickDelete")
       /\ UNCHANGED <<committed, writes>>

\* bookMemberRepository.deleteMember(bookId, targetUserId) == 0 이면 NOT_EXIST_MEMBER. OWNER 행은 0 행
KickDelete(s) ==
  LET t == req[s][3] IN
  /\ pc[s] = "kickDelete"
  /\ ~LockedByOther(s, t)
  /\ IF View(s, t) # MEMBER
       THEN Abort(s)
       ELSE /\ WriteRow(s, t, NONE)
            /\ Goto(s, "commit")
            /\ UNCHANGED <<committed, req>>

-----------------------------------------------------------------------------

Next ==
  \E s \in Slots :
    \/ TransferCheckOwner(s) \/ TransferReadTarget(s)
    \/ TransferDemote(s) \/ TransferPromote(s)
    \/ LeaveCheck(s) \/ LeaveDelete(s)
    \/ KickCheck(s) \/ KickDelete(s)
    \/ Commit(s)

Spec == Init /\ [][Next]_vars

TypeOK ==
  /\ committed \in [Users -> Roles]
  /\ writes \in [Slots -> [Users -> Roles \cup {KEEP}]]

\* 약속: 커밋된 상태에서 OWNER 는 정확히 한 명
OwnerExactlyOne == Cardinality({u \in Users : committed[u] = OWNER}) = 1

=============================================================================

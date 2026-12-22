import { useId } from "react";
import { useWatch } from "react-hook-form";
import { Button } from "@/shared/ui/Button";
import { Dialog, DialogContent } from "@/shared/ui/Dialog";
import { FormAlert } from "@/shared/ui/FormAlert";
import { FormField } from "@/shared/ui/FormField";
import { Link } from "react-router";
import { useSession } from "@/features/account/viewModel/useSession";
import { Textarea } from "@/shared/ui/Input";
import { WarningNote } from "@/shared/ui/WarningNote";
import { INTRODUCTION_MAX } from "../viewModel/joinRequestSchema";
import {
  useJoinRequestFormViewModel,
  type JoinTarget,
} from "../viewModel/useJoinRequestFormViewModel";

/** FR-MEM-02: gửi yêu cầu gia nhập kèm lời giới thiệu; CLB dùng MSSV thì lấy MSSV từ hồ sơ. */
export function JoinRequestDialog({
  target,
  onClose,
}: {
  target: JoinTarget | null;
  onClose: () => void;
}) {
  const formId = useId();
  const vm = useJoinRequestFormViewModel(target, onClose);
  const studentInfo = useSession().data?.studentInfo ?? null;
  const close = () => {
    vm.reset();
    onClose();
  };
  const { register, formState, control } = vm.form;
  const introduction = useWatch({ control, name: "introduction" });

  return (
    <Dialog
      open={target !== null}
      onOpenChange={(open) => !open && !vm.pending && close()}
    >
      {target && (
        <DialogContent
          title={`Xin gia nhập ${target.name}`}
          description="Hãy giới thiệu về bản thân và lý do muốn tham gia CLB. Ban chủ nhiệm sẽ xem xét và phản hồi trong thời gian sớm nhất bạn nhé!"
          footer={
            <>
              <Button variant="ghost" onClick={close} disabled={vm.pending}>
                Hủy bỏ
              </Button>
              <Button type="submit" form={formId} loading={vm.pending}>
                Gửi yêu cầu
              </Button>
            </>
          }
        >
          <form
            id={formId}
            noValidate
            onSubmit={vm.submit}
            className="space-y-5"
          >
            <FormField
              label="Lời giới thiệu"
              required
              error={formState.errors.introduction?.message}
              hint={`${introduction.trim().length}/${INTRODUCTION_MAX} ký tự`}
            >
              <Textarea
                rows={5}
                maxLength={INTRODUCTION_MAX}
                {...register("introduction")}
              />
            </FormField>
            {target.collectsStudentId &&
              (studentInfo ? (
                <p className="rounded-xl bg-muted/60 p-3 text-sm">
                  CLB dùng MSSV {studentInfo.studentId}, lớp{" "}
                  {studentInfo.className} trong hồ sơ của bạn.
                </p>
              ) : (
                <WarningNote>
                  <p>
                    CLB này dùng MSSV của thành viên. Cập nhật MSSV, khoa, lớp
                    trong{" "}
                    <Link to="/me/profile" className="font-semibold underline">
                      hồ sơ
                    </Link>{" "}
                    trước khi gửi.
                  </p>
                </WarningNote>
              ))}
            <FormAlert message={vm.errorMessage} />
          </form>
        </DialogContent>
      )}
    </Dialog>
  );
}

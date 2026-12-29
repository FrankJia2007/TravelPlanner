import TimePicker24 from "./TimePicker24";
import { Controller, useForm } from "react-hook-form";
import Modal from "@/components/ui/Modal";
import Input from "@/components/ui/Input";
import Button from "@/components/ui/Button";
import type { Item, ActivityFields } from "@/lib/types/itinerary";
import { activitySchema } from "../activities";

type Values = {
  title: string;
  start_time: string;
  end_time: string;
  amount: string;
  notes: string;
};
export default function ActivityDialog({
  item,
  currency,
  onClose,
  onSubmit,
}: {
  item?: Item;
  currency: string;
  onClose: () => void;
  onSubmit: (fields: ActivityFields) => void;
}) {
  const {
    register,
    control,
    handleSubmit,
    setError,
    formState: { errors },
  } = useForm<Values>({
    defaultValues: {
      title: item?.title ?? "",
      start_time: item?.start_time ?? "",
      end_time: item?.end_time ?? "",
      notes: item?.notes ?? "",
      amount: item?.est_cost?.amount.toString() ?? "",
    },
  });
  return (
    <Modal title={item ? "Edit activity" : "Add activity"} onClose={onClose}>
      <form
        className="grid gap-3 text-sm"
        onSubmit={handleSubmit((values) => {
          const result = activitySchema(currency, !!item?.place).safeParse({
            title: values.title.trim() || null,
            start_time: values.start_time || null,
            end_time: values.end_time || null,
            est_cost:
              values.amount === ""
                ? null
                : { amount: Number(values.amount), currency },
            notes: values.notes || null,
          });
          if (!result.success) {
            setError("root", { message: result.error.issues[0].message });
            return;
          }
          onSubmit(result.data);
          onClose();
        })}
      >
        <label>
          Activity title
          <Input
            {...register("title")}
            placeholder={item?.place?.name}
            required={!item?.place}
            maxLength={200}
          />
        </label>
        {!item && (
          <div className="grid grid-cols-2 gap-3">
            <Controller
              control={control}
              name="start_time"
              render={({ field }) => (
                <TimePicker24
                  label="Start time"
                  value={field.value}
                  onChange={field.onChange}
                />
              )}
            />
            <Controller
              control={control}
              name="end_time"
              render={({ field }) => (
                <TimePicker24
                  label="End time"
                  value={field.value}
                  onChange={field.onChange}
                />
              )}
            />
          </div>
        )}
        <label>
          Group cost ({currency})
          <Input
            type="number"
            step="any"
            min="0"
            placeholder="Optional"
            {...register("amount")}
          />
        </label>
        <label>
          Notes
          <textarea
            className="mt-2 block w-full rounded-md border bg-card p-3"
            maxLength={1000}
            {...register("notes")}
          />
        </label>
        {errors.root && (
          <p role="alert" className="text-destructive">
            {errors.root.message}
          </p>
        )}
        <div className="flex justify-between">
          <button type="button" onClick={onClose}>
            Cancel
          </button>
          <Button>{item ? "Update" : "Add activity"}</Button>
        </div>
      </form>
    </Modal>
  );
}

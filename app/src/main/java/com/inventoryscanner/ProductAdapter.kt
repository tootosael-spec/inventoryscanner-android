package com.inventoryscanner

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class ProductAdapter(private val items: MutableList<Product>, private val onDelete: (Int) -> Unit) :
    RecyclerView.Adapter<ProductAdapter.Holder>() {
    class Holder(v: View) : RecyclerView.ViewHolder(v) {
        val name: TextView = v.findViewById(android.R.id.text1)
        val detail: TextView = v.findViewById(android.R.id.text2)
        val delete: ImageButton = v.findViewById(R.id.deleteButton)
    }
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.row_product, parent, false)
        return Holder(v)
    }
    override fun getItemCount() = items.size
    override fun onBindViewHolder(h: Holder, position: Int) {
        val p = items[position]
        h.name.text = p.name
        h.detail.text = "الباركود: ${p.barcode}  •  الكمية: ${p.quantity}"
        h.delete.setOnClickListener { val i = h.bindingAdapterPosition; if (i != RecyclerView.NO_POSITION) onDelete(i) }
    }
}

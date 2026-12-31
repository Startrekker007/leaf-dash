package com.example.myapplication;

import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import com.example.myapplication.elm327.ELM327;
import com.example.myapplication.ui.RecyclerAdaptor;

import java.util.ArrayList;
import java.util.List;

/**
 * A simple {@link Fragment} subclass.
 * Use the {@link elm327console#newInstance} factory method to
 * create an instance of this fragment.
 */
public class elm327console extends Fragment {

    // TODO: Rename parameter arguments, choose names that match
    // the fragment initialization parameters, e.g. ARG_ITEM_NUMBER
    private static final String ARG_PARAM1 = "param1";
    private static final String ARG_PARAM2 = "param2";

    // TODO: Rename and change types of parameters
    private String mParam1;
    private String mParam2;


    public elm327console() {
        // Required empty public constructor
    }

    /**
     * Use this factory method to create a new instance of
     * this fragment using the provided parameters.
     *
     * @param param1 Parameter 1.
     * @param param2 Parameter 2.
     * @return A new instance of fragment elm327console.
     */
    // TODO: Rename and change types and number of parameters
    public static elm327console newInstance(String param1, String param2) {
        elm327console fragment = new elm327console();
        Bundle args = new Bundle();
        args.putString(ARG_PARAM1, param1);
        args.putString(ARG_PARAM2, param2);
        fragment.setArguments(args);
        return fragment;
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getArguments() != null) {
            mParam1 = getArguments().getString(ARG_PARAM1);
            mParam2 = getArguments().getString(ARG_PARAM2);
        }

    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        // Inflate the layout for this fragment
        return inflater.inflate(R.layout.fragment_elm327console, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        RecyclerView rv = view.findViewById(R.id.recycler);
        rv.setLayoutManager(new LinearLayoutManager(requireContext()));

        RecyclerAdaptor adapter = new RecyclerAdaptor(new ArrayList<>());
        rv.setAdapter(adapter);
        if (!(requireActivity() instanceof MainActivity)) {
            return;
        }

        ELM327 elm327 = ((MainActivity) requireActivity()).getOBD2();
        if (elm327 == null) {
            return;
        }

        elm327.onTerminalFragmentCreated(new ELM327.TerminalListener() {
            @Override
            public void onTerminalLinesReady(List<String> snapshot) {
                if (!isAdded() || getView() == null) return;
                for (String line : snapshot){
                    Log.d("DEBUG", line);
                }
                adapter.setItems(snapshot); // or whatever your adapter's replace method is
                if (adapter.getItemCount() > 0) {
                    rv.scrollToPosition(adapter.getItemCount() - 1);
                }
            }

            @Override
            public void onTerminalLineAppended(String line) {
                if (!isAdded() || getView() == null) return;
                adapter.addItem(line);
                rv.scrollToPosition(adapter.getItemCount() - 1);
            }
        });
    }

    @Override
    public void onDestroyView() {
        if (!(requireActivity() instanceof MainActivity)) {
            return;
        }

        ELM327 elm327 = ((MainActivity) requireActivity()).getOBD2();
        if (elm327 == null) {
            return;
        }
        elm327.onTerminalFragmentDestroyed();
        RecyclerView rv = getView() != null ? getView().findViewById(R.id.recycler) : null;
        if (rv != null) {
            rv.setAdapter(null);
        }
        super.onDestroyView();
    }
}